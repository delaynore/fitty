package com.delaynore.fitty.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.SUMMARY_ACHIEVEMENTS_COLLAPSED_LIMIT
import com.delaynore.fitty.domain.SummaryAchievementCard
import com.delaynore.fitty.domain.SummaryCelebrationKind
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.splitMetricValueAndUnit
import com.delaynore.fitty.platform.achievements.areSystemAnimationsEnabled
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun WorkoutSummaryAchievementsBlock(
    workoutId: Long,
    achievements: WorkoutSummaryAchievements,
    modifier: Modifier = Modifier,
) {
    if (achievements.cards.isEmpty()) return

    val context = LocalContext.current
    var expanded by rememberSaveable(workoutId) { mutableStateOf(false) }
    var animationPlayed by rememberSaveable(workoutId) { mutableStateOf(false) }
    val animEnabled = remember(context) { areSystemAnimationsEnabled(context) }
    val shouldAnimate = achievements.shouldCelebrate && animEnabled && !animationPlayed

    val iconScale = remember { Animatable(1f) }
    val cardScale = remember { Animatable(1f) }

    LaunchedEffect(shouldAnimate, achievements.hasFestiveAchievement) {
        if (!shouldAnimate) return@LaunchedEffect
        animationPlayed = true
        if (achievements.hasFestiveAchievement) {
            cardScale.snapTo(0.96f)
            iconScale.snapTo(0.8f)
            cardScale.animateTo(1.02f, animationSpec = tween(220, easing = FastOutSlowInEasing))
            iconScale.animateTo(1.32f, animationSpec = tween(180, easing = FastOutSlowInEasing))
            cardScale.animateTo(1f, animationSpec = tween(200, easing = FastOutSlowInEasing))
            iconScale.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        } else {
            iconScale.snapTo(1f)
            iconScale.animateTo(1.26f, animationSpec = tween(160, easing = FastOutSlowInEasing))
            iconScale.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }
    }

    val visibleCards = if (expanded || achievements.cards.size <= SUMMARY_ACHIEVEMENTS_COLLAPSED_LIMIT) {
        achievements.cards
    } else {
        achievements.cards.take(SUMMARY_ACHIEVEMENTS_COLLAPSED_LIMIT)
    }
    val hiddenCount = (achievements.cards.size - SUMMARY_ACHIEVEMENTS_COLLAPSED_LIMIT).coerceAtLeast(0)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale.value
                scaleY = cardScale.value
            }
            .testTag("summary-achievements-block"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FittyTheme.colors.prGoldContainer,
                            MaterialTheme.colorScheme.surface,
                        ),
                    ),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .graphicsLayer {
                                scaleX = iconScale.value
                                scaleY = iconScale.value
                            }
                            .clip(CircleShape)
                            .background(FittyTheme.colors.prGoldContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                            FittyGlyph(FittyIcon.Trophy, size = 18.dp)
                        }
                    }
                    Text(
                        text = "Достижения",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(FittyTheme.colors.prGold)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                        .testTag("summary-achievements-count"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = achievements.totalCount.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            visibleCards.forEach { card ->
                SummaryAchievementItem(card = card)
            }

            if (hiddenCount > 0) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("summary-achievements-expand"),
                ) {
                    Text(
                        text = if (expanded) "Скрыть" else "Показать все (${achievements.totalCount})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = FittyTheme.colors.prGold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryAchievementItem(card: SummaryAchievementCard) {
    val isFestive = card.celebrationKind == SummaryCelebrationKind.FESTIVE
    val borderColor = if (isFestive) FittyTheme.colors.prGoldBorder else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (isFestive) {
        FittyTheme.colors.prGoldContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary-achievement-card-${card.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isFestive) FittyTheme.colors.prGold else MaterialTheme.colorScheme.primaryContainer,
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = card.badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            ),
                            color = if (isFestive) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                FittyTheme.colors.prOnGoldContainer
                            },
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.padding(start = 8.dp))

                val (valuePart, unitPart) = splitMetricValueAndUnit(card.valueText)
                FittyMetricText(
                    value = valuePart,
                    unit = unitPart,
                    valueStyle = FittyTheme.typography.metric.copy(fontSize = 16.sp),
                    color = FittyTheme.colors.prGold,
                )
            }

            card.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (card.details.size > 1) {
                Spacer(modifier = Modifier.height(2.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    card.details.forEach { detail ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = detail.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(detail.valueText, detail.previousText).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
