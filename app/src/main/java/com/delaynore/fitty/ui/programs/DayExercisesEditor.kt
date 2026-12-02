package com.delaynore.fitty.ui.programs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.DURATION_STEP_SECONDS
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.ExerciseTargetValidation
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.MIN_DURATION_SECONDS
import com.delaynore.fitty.domain.formatAutoDistance
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.DragHandleZone
import com.delaynore.fitty.ui.DragReorderState
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.dragReorderItem
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.rememberDragReorderState
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun DayExercisesEditor(
    day: TrainingDayDraft,
    expandedExerciseId: Long?,
    alternatingWeeks: Boolean = false,
    lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
    showErrors: Boolean,
    scrollState: ScrollState,
    viewport: () -> LayoutCoordinates?,
    onToggleExpanded: (Long) -> Unit,
    onCollapseExpanded: () -> Unit,
    onPickExercise: (Long?) -> Unit,
    onChange: (Long, (ExerciseDraft) -> ExerciseDraft) -> Unit,
    onResetLightToRule: (Long) -> Unit = {},
    onEnableManualLight: (Long) -> Unit = {},
    onDelete: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
) {
    val focus = LocalFocusManager.current
    val reorderState = rememberDragReorderState()

    LaunchedEffect(expandedExerciseId, day.exercises.size) {
        if (expandedExerciseId != null && day.exercises.lastOrNull()?.id == expandedExerciseId) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val handleWidth = if (maxWidth <= 360.dp) 38.dp else 42.dp
        val exerciseIds = day.exercises.map { it.id }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            day.exercises.forEachIndexed { index, exercise ->
                key(exercise.id) {
                    ExerciseEditorCard(
                        exercise = exercise,
                        index = index,
                        exerciseCount = day.exercises.size,
                        exerciseIds = exerciseIds,
                        handleWidth = handleWidth,
                        expanded = expandedExerciseId == exercise.id,
                        alternatingWeeks = alternatingWeeks,
                        lightWeekRule = lightWeekRule,
                        showErrors = showErrors,
                        reorderState = reorderState,
                        onToggle = {
                            focus.clearFocus()
                            onToggleExpanded(exercise.id)
                        },
                        onDragStart = {
                            focus.clearFocus()
                            onCollapseExpanded()
                        },
                        onChange = { change -> onChange(exercise.id, change) },
                        onResetLightToRule = { onResetLightToRule(exercise.id) },
                        onEnableManualLight = { onEnableManualLight(exercise.id) },
                        onReplace = {
                            focus.clearFocus()
                            onPickExercise(exercise.id)
                        },
                        onDelete = {
                            focus.clearFocus()
                            onDelete(exercise.id)
                        },
                        onMove = onMove,
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    focus.clearFocus()
                    onPickExercise(null)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Добавить упражнение") }
        }
    }
}

@Composable
private fun ExerciseEditorCard(
    exercise: ExerciseDraft,
    index: Int,
    exerciseCount: Int,
    exerciseIds: List<Long>,
    handleWidth: Dp,
    expanded: Boolean,
    alternatingWeeks: Boolean,
    lightWeekRule: LightWeekRule,
    showErrors: Boolean,
    reorderState: DragReorderState,
    onToggle: () -> Unit,
    onDragStart: () -> Unit,
    onChange: ((ExerciseDraft) -> ExerciseDraft) -> Unit,
    onResetLightToRule: () -> Unit,
    onEnableManualLight: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Long, Int) -> Unit,
) {
    val isDragging = reorderState.draggingId == exercise.id
    val invalid = showErrors && !exercise.valid
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "exercise-chevron",
    )
    val containerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainer
        invalid -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        isDragging -> BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
        invalid -> BorderStroke(1.dp, FittyTheme.colors.errorBorder)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exercise-card-${exercise.id}")
            .dragReorderItem(exercise.id, reorderState),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DragHandleZone(
                    id = exercise.id,
                    index = index,
                    itemCount = exerciseCount,
                    orderedIds = exerciseIds,
                    itemLabel = exercise.name,
                    enabled = exerciseCount > 1,
                    reorderState = reorderState,
                    onDragStart = onDragStart,
                    onMove = onMove,
                    modifier = Modifier
                        .width(handleWidth)
                        .fillMaxHeight()
                        .heightIn(min = 56.dp),
                )

                VerticalDivider(
                    modifier = Modifier.fillMaxHeight(),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто"
                        }
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ListTitleText(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        ExerciseSummaryRow(
                            exercise = exercise,
                            alternatingWeeks = alternatingWeeks,
                            showInvalidPill = invalid && !expanded,
                        )
                    }
                    Text(
                        text = "⌄",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevronRotation),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Fixed 44dp Progression row
                        Row(
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Прогрессия",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Switch(
                                checked = exercise.progressionEnabled,
                                onCheckedChange = { enabled ->
                                    onChange { it.copy(progressionEnabled = enabled) }
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Прогрессия для «${exercise.name}»"
                                },
                            )
                        }

                        // Heavy week target block
                        TargetWeekBlock(
                            headerLabel = if (alternatingWeeks) "🟠 Тяжёлая неделя" else null,
                            badgeLabel = null,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            showResetChip = false,
                            onReset = {},
                            type = exercise.type,
                            resetKey = exercise.id,
                            sets = exercise.sets,
                            target = exercise.target,
                            targetMax = exercise.targetMax,
                            repsMode = exercise.repsMode,
                            distanceUnit = exercise.distanceUnit,
                            validation = exercise.heavyValidation,
                            showErrors = showErrors,
                            isHeavy = true,
                            onSetsChange = { v -> onChange { it.copy(sets = v) } },
                            onTargetChange = { v -> onChange { it.copy(target = v) } },
                            onTargetMaxChange = { v -> onChange { it.copy(targetMax = v) } },
                            onRepsModeChange = { mode ->
                                onChange {
                                    when (mode) {
                                        RepsTargetMode.NONE -> it.copy(repsMode = mode, target = "", targetMax = "")
                                        RepsTargetMode.EXACT -> it.copy(repsMode = mode, targetMax = "")
                                        RepsTargetMode.RANGE -> it.copy(repsMode = mode)
                                    }
                                }
                            },
                            onApply8To12Preset = {
                                onChange {
                                    it.copy(repsMode = RepsTargetMode.RANGE, target = "8", targetMax = "12")
                                }
                            },
                            onDistanceUnitChange = { unit -> onChange { it.copy(distanceUnit = unit) } },
                        )

                        // Light week block (only when alternatingWeeks is enabled)
                        if (alternatingWeeks) {
                            if (!exercise.progressionEnabled && !exercise.lightManualOverride) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, FittyTheme.colors.loadLightBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Лёгкая неделя — как тяжёлая",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onEnableManualLight,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text("Задать вручную", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            } else if (exercise.lightAutoPaused && !exercise.lightManualOverride) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, FittyTheme.colors.loadLightBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "🔵 Лёгкая неделя: авторасчёт на паузе — исправь тяжёлую цель.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            } else {
                                TargetWeekBlock(
                                    headerLabel = "🔵 Лёгкая неделя",
                                    badgeLabel = if (exercise.lightManualOverride) "ручн." else "АВТО",
                                    borderColor = if (exercise.lightManualOverride) {
                                        FittyTheme.colors.loadLight
                                    } else {
                                        FittyTheme.colors.loadLightBorder
                                    },
                                    containerColor = FittyTheme.colors.loadLightContainer,
                                    showResetChip = exercise.lightManualOverride && lightWeekRule != LightWeekRule.MANUAL,
                                    onReset = onResetLightToRule,
                                    hintText = exercise.lightHint?.let { hint ->
                                        when (hint) {
                                            LightWeekHint.LOWER_WEIGHT_BY_FEEL -> "Снизь вес по ощущениям"
                                            LightWeekHint.EASIER_BY_FEEL -> "Выполни легче по ощущениям"
                                        }
                                    },
                                    type = exercise.type,
                                    resetKey = exercise.id * 31 + (if (exercise.lightManualOverride) 1 else 0),
                                    sets = exercise.lightSets,
                                    target = exercise.lightTarget,
                                    targetMax = exercise.lightTargetMax,
                                    repsMode = exercise.lightRepsMode,
                                    distanceUnit = exercise.lightDistanceUnit,
                                    validation = exercise.lightValidation,
                                    showErrors = showErrors,
                                    isHeavy = false,
                                    onSetsChange = { v ->
                                        onChange { it.copy(lightManualOverride = true, lightSets = v) }
                                    },
                                    onTargetChange = { v ->
                                        onChange { it.copy(lightManualOverride = true, lightTarget = v) }
                                    },
                                    onTargetMaxChange = { v ->
                                        onChange { it.copy(lightManualOverride = true, lightTargetMax = v) }
                                    },
                                    onRepsModeChange = { mode ->
                                        onChange {
                                            when (mode) {
                                                RepsTargetMode.NONE -> it.copy(
                                                    lightManualOverride = true,
                                                    lightRepsMode = mode,
                                                    lightTarget = "",
                                                    lightTargetMax = "",
                                                )
                                                RepsTargetMode.EXACT -> it.copy(
                                                    lightManualOverride = true,
                                                    lightRepsMode = mode,
                                                    lightTargetMax = "",
                                                )
                                                RepsTargetMode.RANGE -> it.copy(
                                                    lightManualOverride = true,
                                                    lightRepsMode = mode,
                                                )
                                            }
                                        }
                                    },
                                    onApply8To12Preset = {
                                        onChange {
                                            it.copy(
                                                lightManualOverride = true,
                                                lightRepsMode = RepsTargetMode.RANGE,
                                                lightTarget = "8",
                                                lightTargetMax = "12",
                                            )
                                        }
                                    },
                                    onDistanceUnitChange = { unit ->
                                        // Changing display unit on light side does NOT set lightManualOverride
                                        onChange { ex ->
                                            val formatted = (ex.effectiveLightGoal as? ExerciseGoal.Distance)?.let { d ->
                                                when (unit) {
                                                    DistanceDisplayUnit.METERS -> formatDecimal(d.meters)
                                                    DistanceDisplayUnit.KILOMETERS -> formatDecimal(d.meters / 1000.0)
                                                }
                                            } ?: ex.lightTarget
                                            ex.copy(lightDistanceUnit = unit, lightTarget = formatted)
                                        }
                                    },
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = onReplace,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text("⇄ Заменить упражнение")
                            }
                            TextButton(
                                onClick = onDelete,
                                shape = CircleShape,
                                colors = ButtonDefaults.textButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                modifier = Modifier.semantics {
                                    contentDescription = "Удалить упражнение «${exercise.name}»"
                                },
                            ) {
                                Text("Удалить")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseSummaryRow(
    exercise: ExerciseDraft,
    alternatingWeeks: Boolean,
    showInvalidPill: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showInvalidPill) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
            ) {
                Text(
                    text = "Проверь цель",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            return
        }

        val heavyText = formatRecommendation(exercise.heavyValidation.sets.value, exercise.goal)
        if (!alternatingWeeks) {
            Text(
                text = heavyText ?: "Без цели",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (!exercise.progressionEnabled && !exercise.lightManualOverride) {
            Text(
                text = "${heavyText ?: "Без цели"} · без прогрессии (= лёгкая)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            val lightGoalText = formatLightSummary(exercise)
            val suffix = if (exercise.lightManualOverride) " · ручн." else ""
            Text(
                text = "🟠 ${heavyText ?: "Без цели"} → 🔵 ${lightGoalText ?: "Без цели"}$suffix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatLightSummary(exercise: ExerciseDraft): String? {
    val sets = exercise.effectiveLightSets
    val goal = exercise.effectiveLightGoal
    if (goal is ExerciseGoal.Distance && !exercise.lightManualOverride) {
        val dist = formatAutoDistance(goal.meters)
        return if (sets != null) "$sets × $dist" else dist
    }
    return formatRecommendation(sets, goal)
}

@Composable
private fun TargetWeekBlock(
    headerLabel: String?,
    badgeLabel: String?,
    borderColor: androidx.compose.ui.graphics.Color,
    containerColor: androidx.compose.ui.graphics.Color,
    showResetChip: Boolean,
    onReset: () -> Unit,
    hintText: String? = null,
    type: ExerciseType,
    resetKey: Any,
    sets: String,
    target: String,
    targetMax: String,
    repsMode: RepsTargetMode,
    distanceUnit: DistanceDisplayUnit,
    validation: ExerciseTargetValidation,
    showErrors: Boolean,
    isHeavy: Boolean,
    onSetsChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onTargetMaxChange: (String) -> Unit,
    onRepsModeChange: (RepsTargetMode) -> Unit,
    onApply8To12Preset: () -> Unit,
    onDistanceUnitChange: (DistanceDisplayUnit) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (headerLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = headerLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (badgeLabel != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, borderColor),
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (showResetChip) {
                        TextButton(
                            onClick = onReset,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("↺ Сбросить к правилу", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (type == ExerciseType.WEIGHT_AND_REPS || type == ExerciseType.REPS) {
                val is8To12Active = repsMode == RepsTargetMode.RANGE && target.trim() == "8" && targetMax.trim() == "12"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModeChip("Точно", repsMode == RepsTargetMode.EXACT, Modifier.weight(1f)) {
                            onRepsModeChange(RepsTargetMode.EXACT)
                        }
                        ModeChip("Диапазон", repsMode == RepsTargetMode.RANGE, Modifier.weight(1f)) {
                            onRepsModeChange(RepsTargetMode.RANGE)
                        }
                        ModeChip("Без цели", repsMode == RepsTargetMode.NONE, Modifier.weight(1f)) {
                            onRepsModeChange(RepsTargetMode.NONE)
                        }
                    }
                    Surface(
                        onClick = onApply8To12Preset,
                        shape = CircleShape,
                        color = if (is8To12Active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (is8To12Active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.width(56.dp).height(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "8–12",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (is8To12Active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DraftTextField(
                    value = sets,
                    resetKey = resetKey,
                    onValueChange = onSetsChange,
                    label = { Text("Подходы") },
                    singleLine = true,
                    isError = !validation.sets.isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(0.9f)
                        .then(if (isHeavy) Modifier.testTag("recommendation-sets") else Modifier),
                )

                when (type) {
                    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> {
                        when (repsMode) {
                            RepsTargetMode.EXACT -> {
                                DraftTextField(
                                    value = target,
                                    resetKey = resetKey,
                                    onValueChange = onTargetChange,
                                    label = { Text(type.measureLabel) },
                                    singleLine = true,
                                    isError = !validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .then(if (isHeavy) Modifier.testTag("recommendation-${type.measureTag}") else Modifier),
                                )
                            }
                            RepsTargetMode.RANGE -> {
                                DraftTextField(
                                    value = target,
                                    resetKey = resetKey,
                                    onValueChange = onTargetChange,
                                    label = { Text("От") },
                                    singleLine = true,
                                    isError = !validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.55f),
                                )
                                DraftTextField(
                                    value = targetMax,
                                    resetKey = resetKey,
                                    onValueChange = onTargetMaxChange,
                                    label = { Text("До") },
                                    singleLine = true,
                                    isError = !validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.55f),
                                )
                            }
                            RepsTargetMode.NONE -> {
                                Box(
                                    modifier = Modifier.weight(1.1f).height(38.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = "Без цели по повторам",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FittyTheme.colors.textDim,
                                    )
                                }
                            }
                        }
                    }
                    ExerciseType.DURATION -> {
                        val currentSec = target.trim().toIntOrNull() ?: 0
                        TextButton(
                            onClick = {
                                val next = (currentSec - DURATION_STEP_SECONDS).coerceAtLeast(MIN_DURATION_SECONDS)
                                onTargetChange(next.toString())
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) { Text("−5с") }
                        DraftTextField(
                            value = target,
                            resetKey = resetKey,
                            onValueChange = onTargetChange,
                            label = { Text(type.measureLabel) },
                            singleLine = true,
                            isError = !validation.goal.isValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .then(if (isHeavy) Modifier.testTag("recommendation-${type.measureTag}") else Modifier),
                        )
                        TextButton(
                            onClick = {
                                val next = if (currentSec < MIN_DURATION_SECONDS) MIN_DURATION_SECONDS else currentSec + DURATION_STEP_SECONDS
                                onTargetChange(next.toString())
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) { Text("+5с") }
                    }
                    ExerciseType.DISTANCE -> {
                        DraftTextField(
                            value = target,
                            resetKey = resetKey,
                            onValueChange = onTargetChange,
                            label = {
                                Text(if (distanceUnit == DistanceDisplayUnit.METERS) "Дистанция, м" else "Дистанция, км")
                            },
                            singleLine = true,
                            isError = !validation.goal.isValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .then(if (isHeavy) Modifier.testTag("recommendation-${type.measureTag}") else Modifier),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ModeChip("м", distanceUnit == DistanceDisplayUnit.METERS) {
                                onDistanceUnitChange(DistanceDisplayUnit.METERS)
                            }
                            ModeChip("км", distanceUnit == DistanceDisplayUnit.KILOMETERS) {
                                onDistanceUnitChange(DistanceDisplayUnit.KILOMETERS)
                            }
                        }
                    }
                }
            }

            if (hintText != null) {
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onLoadLightContainer,
                )
            }

            val errorMessage = (validation.sets.error ?: validation.goal.error)?.message()
            if (errorMessage != null && (showErrors || !validation.isValid)) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) FittyTheme.colors.primaryBorder else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier.height(32.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
