package com.delaynore.fitty.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.SummaryExerciseCard
import com.delaynore.fitty.domain.SummaryHero
import com.delaynore.fitty.domain.SummaryPill
import com.delaynore.fitty.domain.SummaryPillKind
import com.delaynore.fitty.domain.SummarySetCapsule
import com.delaynore.fitty.domain.SummarySetTone
import com.delaynore.fitty.domain.SummaryWeightLabel
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.WorkoutSummaryDisplay
import com.delaynore.fitty.domain.BodyWeightLoadIncrease
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.ui.BodyWeightLoadIncreaseText
import com.delaynore.fitty.ui.TonnageCard
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.buildSessionLoadLamps
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun WorkoutSummaryScreen(
    viewModel: WorkoutSummaryViewModel,
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onDone)
    WorkoutSummaryContent(
        state = state,
        onDone = onDone,
    )
}

@Composable
internal fun WorkoutSummaryContent(
    state: WorkoutSummaryUiState,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("workout-summary-screen"),
    ) {
        when {
            !state.loaded -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.summary == null -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Тренировка не найдена",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                WorkoutSummaryBody(
                    workoutId = state.workoutId,
                    summary = state.summary,
                    achievements = state.achievements,
                    tonnage = state.tonnage,
                    tonnageMode = state.tonnageMode,
                    bodyWeightLoadIncreases = state.bodyWeightLoadIncreases,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("summary-done-button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = "Готово",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun WorkoutSummaryBody(
    workoutId: Long,
    summary: WorkoutSummaryDisplay,
    achievements: WorkoutSummaryAchievements,
    tonnage: TonnageComparison?,
    tonnageMode: TonnageDisplayMode,
    bodyWeightLoadIncreases: Map<Long, BodyWeightLoadIncrease>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("summary-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") {
            SummaryHeader(summary = summary)
        }

        item(key = "hero") {
            Spacer(modifier = Modifier.height(4.dp))
            SummaryHeroCard(hero = summary.hero)
        }

        if (achievements.cards.isNotEmpty()) {
            item(key = "achievements") {
                Spacer(modifier = Modifier.height(2.dp))
                WorkoutSummaryAchievementsBlock(
                    workoutId = workoutId,
                    achievements = achievements,
                )
            }
        }

        if (tonnage != null) {
            item(key = "tonnage") {
                TonnageCard(tonnage, tonnageMode, Modifier.fillMaxWidth().testTag("summary-external-tonnage"))
            }
        } else summary.externalTonnageLabel?.let { tonnageLabel ->
            item(key = "external-tonnage") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("summary-external-tonnage"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Внешний тоннаж",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = tonnageLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        summary.sections.forEach { section ->
            item(key = "section-${section.title}") {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 2.dp, top = 8.dp)
                        .testTag("summary-section-header"),
                )
            }
            items(
                items = section.exercises,
                key = { card -> "exercise-${card.exerciseId}" },
            ) { card ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SummaryExerciseRow(card = card)
                    bodyWeightLoadIncreases[card.exerciseId]?.let { BodyWeightLoadIncreaseText(it) }
                }
            }
        }
    }
}

@Composable
private fun SummaryHeader(summary: WorkoutSummaryDisplay) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Тренировка завершена",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            summary.durationLabel?.let { duration ->
                Text(
                    text = duration,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("summary-duration"),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = summary.dayName,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("summary-day-name"),
        )

        Spacer(modifier = Modifier.height(5.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LoadLamps(
                lamps = buildSessionLoadLamps(
                    weekVariant = summary.weekVariant,
                    isLightened = summary.isLightened,
                ),
            )
            Text(
                text = summary.loadLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("summary-load-label"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryHeroCard(hero: SummaryHero) {
    val startColor = if (hero.isLightened) {
        FittyTheme.colors.summaryHeroEasedStart
    } else {
        FittyTheme.colors.summaryHeroStart
    }
    val metricColor = if (hero.isLightened) {
        FittyTheme.colors.loadEase
    } else {
        MaterialTheme.colorScheme.primary
    }
    val unitColor = if (hero.isLightened) {
        FittyTheme.colors.onLoadEaseContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(startColor, MaterialTheme.colorScheme.surface)))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("summary-hero-card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = hero.eyebrow,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(4.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SummaryHeroMetric(
                    value = hero.primaryMetricValue,
                    unit = hero.primaryMetricUnit,
                    valueColor = metricColor,
                    unitColor = unitColor,
                )
                if (hero.secondaryMetricValue != null && hero.secondaryMetricUnit != null) {
                    SummaryHeroMetric(
                        value = hero.secondaryMetricValue,
                        unit = hero.secondaryMetricUnit,
                        valueColor = metricColor,
                        unitColor = unitColor,
                    )
                }
            }

            hero.note?.let { note ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hero.isLightened) {
                        FittyTheme.colors.onLoadEaseContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryHeroMetric(
    value: String,
    unit: String,
    valueColor: Color,
    unitColor: Color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = value,
            style = FittyTheme.typography.displayMedium.copy(
                fontSize = 30.sp,
                lineHeight = 32.sp,
            ),
            color = valueColor,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
            ),
            color = unitColor,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryExerciseRow(card: SummaryExerciseCard) {
    val containerColor = if (card.isProgress) {
        FittyTheme.colors.summaryProgressCardBg
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (card.isProgress) {
        BorderStroke(1.dp, FittyTheme.colors.summaryProgressCardBorder)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary-exercise-card-${card.exerciseId}"),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    card.totalLine?.let { total ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = total,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                card.badge?.let { pill ->
                    Spacer(modifier = Modifier.padding(start = 8.dp))
                    SummaryBadgePill(pill = pill)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                card.weightLabel?.let { weight ->
                    SummaryWeightPill(weight = weight)
                }
                card.setCapsules.forEach { capsule ->
                    SummarySetPill(capsule = capsule)
                }
            }

            card.previousLine?.let { previous ->
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = previous,
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
            }
        }
    }
}

@Composable
private fun SummaryBadgePill(pill: SummaryPill) {
    val bgColor = when (pill.kind) {
        SummaryPillKind.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
        SummaryPillKind.UP -> MaterialTheme.colorScheme.primaryContainer
        SummaryPillKind.DOWN -> FittyTheme.colors.downContainer
        SummaryPillKind.FIRST -> Color.Transparent
    }
    val textColor = when (pill.kind) {
        SummaryPillKind.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        SummaryPillKind.UP -> MaterialTheme.colorScheme.primary
        SummaryPillKind.DOWN -> FittyTheme.colors.onDownContainer
        SummaryPillKind.FIRST -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderModifier = if (pill.kind == SummaryPillKind.FIRST) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .then(borderModifier)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = pill.text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
            ),
            color = textColor,
        )
    }
}

@Composable
private fun SummaryWeightPill(weight: SummaryWeightLabel) {
    val isGrew = weight.tone == SummarySetTone.GREW
    val bgColor = if (isGrew) MaterialTheme.colorScheme.primary else Color.Transparent
    val fgColor = if (isGrew) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(bgColor)
            .padding(horizontal = if (isGrew) 7.dp else 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        FittyMetricText(
            value = weight.value,
            unit = weight.unit,
            valueStyle = FittyTheme.typography.metric.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (isGrew) 16.sp else 17.sp,
                lineHeight = 20.sp,
            ),
            unitStyle = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            ),
            color = fgColor,
        )
    }
}

@Composable
private fun SummarySetPill(capsule: SummarySetCapsule) {
    val bgColor = when (capsule.tone) {
        SummarySetTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
        SummarySetTone.GREW -> MaterialTheme.colorScheme.primary
        SummarySetTone.TONAL_UP -> MaterialTheme.colorScheme.primaryContainer
        SummarySetTone.DIPPED -> FittyTheme.colors.amberContainer
    }
    val fgColor = when (capsule.tone) {
        SummarySetTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        SummarySetTone.GREW -> MaterialTheme.colorScheme.onPrimary
        SummarySetTone.TONAL_UP -> MaterialTheme.colorScheme.onPrimaryContainer
        SummarySetTone.DIPPED -> FittyTheme.colors.amber
    }
    val borderModifier = if (capsule.tone == SummarySetTone.DIPPED) {
        Modifier.border(1.dp, FittyTheme.colors.amberBorder, MaterialTheme.shapes.extraSmall)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 28.dp)
            .height(26.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(bgColor)
            .then(borderModifier)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        FittyMetricText(
            value = capsule.value,
            unit = capsule.unit,
            valueStyle = FittyTheme.typography.metric.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
            ),
            unitStyle = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
            ),
            color = fgColor,
        )
    }
}
