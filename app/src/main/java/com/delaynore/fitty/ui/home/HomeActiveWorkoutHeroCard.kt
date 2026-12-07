package com.delaynore.fitty.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.PulsingLiveDot
import com.delaynore.fitty.ui.toLoadLampKind
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeActiveWorkoutHeroCard(
    hero: HomeActiveWorkoutHero,
    busy: Boolean,
    nowMillis: () -> Long,
    onExpireRestTimer: (Long) -> Unit,
    onContinueWorkout: (Long) -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentNow by rememberUpdatedState(nowMillis)
    val currentOnExpireRest by rememberUpdatedState(onExpireRestTimer)
    var tickNowMillis by remember(hero.setTimer, hero.restDeadlineMillis) {
        mutableLongStateOf(currentNow())
    }
    LaunchedEffect(hero.setTimer, hero.restDeadlineMillis, lifecycle) {
        val setTimer = hero.setTimer
        val restDeadline = hero.restDeadlineMillis
        if (setTimer == null && restDeadline == null) {
            tickNowMillis = currentNow()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            tickNowMillis = currentNow()
            while (setTimer != null || (restDeadline != null && tickNowMillis < restDeadline)) {
                delay(100L)
                tickNowMillis = currentNow()
            }
            if (restDeadline != null && tickNowMillis >= restDeadline) {
                currentOnExpireRest(restDeadline)
            }
        }
    }

    val liveTimer = hero.timerAt(tickNowMillis)
    val isLight = hero.weekVariant == WeekVariant.LIGHT
    val gradientStart = when {
        hero.isLightened -> FittyTheme.colors.homeHeroEasedGradientStart
        isLight -> FittyTheme.colors.loadLightContainer
        else -> FittyTheme.colors.homeHeroDefaultGradientStart
    }
    val borderColor = when {
        hero.isLightened -> FittyTheme.colors.loadEaseBorder
        isLight -> FittyTheme.colors.loadLightBorder
        else -> FittyTheme.colors.primaryBorder
    }
    val shape = MaterialTheme.shapes.large
    val weekLamp = hero.weekVariant.toLoadLampKind()
    val lamps = buildList {
        weekLamp?.let(::add)
        if (hero.isLightened) add(LoadLampKind.Lightened)
    }
    val loadLabel = buildList {
        weekLamp?.label?.let(::add)
        if (hero.isLightened) add("Облегчена")
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

    Surface(
        color = Color.Transparent,
        shape = shape,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-active-hero-card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(gradientStart, MaterialTheme.colorScheme.surface),
                    ),
                )
                .padding(start = 15.dp, end = 15.dp, top = 13.dp, bottom = 14.dp),
        ) {
            // Top row: live status dot + kicker (left) and calm destructive cancel action (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PulsingLiveDot(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Идёт тренировка",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.55.sp,
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable(enabled = !busy, role = Role.Button, onClick = onCancelClick)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("home-hero-cancel-button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Отменить",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Header row: active day name + week/cross-program metadata (left), live timer tile (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ListTitleText(
                        text = hero.dayName,
                        modifier = Modifier.testTag("home-hero-day-name"),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 23.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (lamps.isNotEmpty() || loadLabel != null || hero.crossProgramName != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (lamps.isNotEmpty()) {
                                LoadLamps(lamps = lamps)
                            }
                            if (loadLabel != null) {
                                Text(
                                    text = loadLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (hero.crossProgramName != null) {
                                Text(
                                    text = "из «${hero.crossProgramName}»",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("home-hero-cross-program"),
                                )
                            }
                        }
                    }
                }
                if (liveTimer != null) {
                    HeroTimerTile(timer = liveTimer)
                }
            }

            // Progress block
            HorizontalDivider(
                modifier = Modifier.padding(top = 10.dp, bottom = 9.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hero.exerciseCount > 0 && hero.currentExerciseName != null) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${hero.currentExerciseIndex + 1}/${hero.exerciseCount}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = FittyTheme.colors.textDim,
                        )
                        CompactText(
                            text = hero.currentExerciseName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    text = hero.formattedSetCount,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("home-hero-sets-count"),
                )
            }
            if (hero.segments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 7.dp)
                        .testTag("home-hero-segments"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    hero.segments.forEach { segment ->
                        val barColor = when (segment) {
                            HeroProgressSegment.DONE -> MaterialTheme.colorScheme.primary
                            HeroProgressSegment.CURRENT -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            HeroProgressSegment.UPCOMING -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(barColor),
                        )
                    }
                }
            }

            // Primary CTA
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onContinueWorkout(hero.sessionId) },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .testTag("home-hero-continue-button"),
            ) {
                FittyGlyph(FittyIcon.Play, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                CompactText("Продолжить тренировку")
            }
        }
    }
}

@Composable
private fun HeroTimerTile(
    timer: HomeHeroTimer,
) {
    val isExercise = timer.kind == HeroTimerKind.EXERCISE
    val containerColor = if (isExercise) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0.56f)
    }
    val borderColor = if (isExercise) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    }
    val labelColor = if (isExercise) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .widthIn(min = 84.dp, max = 128.dp)
            .testTag("home-hero-timer-tile"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = timer.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.45.sp,
                ),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("home-hero-timer-label"),
            )
            Text(
                text = timer.displayText,
                style = FittyTheme.typography.metric.copy(
                    fontSize = 26.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("home-hero-timer-value"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CancelWorkoutHomeSheetContent(
    sheet: HomeSheet.CancelWorkout,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lamps = buildList {
        sheet.weekVariant.toLoadLampKind()?.let(::add)
        if (sheet.isLightened) add(LoadLampKind.Lightened)
    }
    FittySheetContent(
        title = "Отменить тренировку?",
        modifier = Modifier.testTag("home-cancel-workout-sheet"),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sheet.dayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (lamps.isNotEmpty()) {
                        LoadLamps(lamps = lamps)
                    }
                    if (sheet.isLightened) {
                        Text(
                            text = "Облегчена",
                            style = MaterialTheme.typography.labelMedium,
                            color = FittyTheme.colors.onLoadEaseContainer,
                        )
                    }
                }
                FullWrapText(
                    text = if (sheet.loggedSetCount == 0) {
                        "Записанных подходов пока нет · тренировка удалится без сохранения в историю"
                    } else {
                        "Записано подходов: ${sheet.loggedSetCount} · они удалятся без сохранения в историю"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        sheet.runningTimerKind?.let { timerKind ->
            val warningText = when (timerKind) {
                HeroTimerKind.EXERCISE -> "Идущий таймер упражнения будет остановлен без записи подхода."
                HeroTimerKind.REST -> "Идущий таймер отдыха будет остановлен."
            }
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.error,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-cancel-timer-warning"),
            ) {
                FullWrapText(
                    text = warningText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        error?.let {
            FullWrapText(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onConfirm,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("home-cancel-workout-confirm"),
            ) {
                Text("Отменить тренировку")
            }
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("home-cancel-workout-dismiss"),
            ) {
                Text("Оставить тренировку")
            }
        }
    }
}
