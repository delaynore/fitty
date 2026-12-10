package com.delaynore.fitty.ui.programs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.DURATION_STEP_SECONDS
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.ExerciseTargetValidation
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.MIN_DURATION_SECONDS
import com.delaynore.fitty.domain.formatAutoDistance
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.DragReorderColumn
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.LoadLamp
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.theme.FittyTheme

private class LightFieldSyncState(
    var lastSnapshot: Triple<String, String, String>,
    var version: Int = 0,
)

private data class TargetBlockStyle(
    val headerLabel: String?,
    val lampKind: LoadLampKind?,
    val badgeLabel: String?,
    val borderColor: Color,
    val dashedBorder: Boolean,
    val containerColor: Color,
    val showResetChip: Boolean,
    val hintText: String? = null,
)

private data class TargetSideDraft(
    val type: ExerciseType,
    val resetKey: Any,
    val sets: String,
    val target: String,
    val targetMax: String,
    val repsMode: RepsTargetMode,
    val distanceUnit: DistanceDisplayUnit,
    val validation: ExerciseTargetValidation,
    val isHeavy: Boolean,
)

private data class TargetSideCallbacks(
    val onSetsChange: (String) -> Unit,
    val onTargetChange: (String) -> Unit,
    val onTargetMaxChange: (String) -> Unit,
    val onProgrammaticTargetChange: (String) -> Unit,
    val onActivateRepsTarget: () -> Unit = {},
    val onDistanceUnitChange: (DistanceDisplayUnit) -> Unit,
    val onReset: () -> Unit = {},
)

private fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    cornerRadius: Dp,
): Modifier = drawWithContent {
    drawContent()
    val strokePx = width.toPx()
    val inset = strokePx / 2f
    val radius = cornerRadius.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - strokePx, size.height - strokePx),
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        ),
    )
}

@Composable
internal fun DayExercisesEditor(
    day: TrainingDayDraft,
    expandedExerciseId: Long?,
    alternatingWeeks: Boolean = false,
    lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
    showErrors: Boolean,
    scrollToExpandedTrigger: Int = 0,
    scrollState: ScrollState,
    viewport: () -> LayoutCoordinates?,
    onToggleExpanded: (Long) -> Unit,
    onCollapseExpanded: () -> Unit,
    onPickExercise: (Long?) -> Unit,
    onChange: (Long, (ExerciseDraft) -> ExerciseDraft) -> Unit,
    onChangeLightDistanceUnit: (Long, DistanceDisplayUnit) -> Unit = { _, _ -> },
    onResetLightToRule: (Long) -> Unit = {},
    onEnableManualLight: (Long) -> Unit = {},
    onDelete: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
) {
    val focus = LocalFocusManager.current
    val itemTops = remember { mutableStateMapOf<Long, Int>() }
    var listTopInScroll by remember { mutableIntStateOf(0) }
    var previousExerciseCount by remember { mutableIntStateOf(day.exercises.size) }

    LaunchedEffect(expandedExerciseId, scrollToExpandedTrigger, day.exercises.size) {
        val addedExercise = day.exercises.size > previousExerciseCount
        previousExerciseCount = day.exercises.size
        val id = expandedExerciseId ?: return@LaunchedEffect
        val shouldScrollForValidation = scrollToExpandedTrigger > 0 && showErrors
        val shouldScrollForNewItem = addedExercise && day.exercises.lastOrNull()?.id == id
        if (!shouldScrollForValidation && !shouldScrollForNewItem) return@LaunchedEffect
        val target = itemTops[id]?.let { top -> (listTopInScroll + top).coerceIn(0, scrollState.maxValue) }
        if (target != null) {
            scrollState.animateScrollTo(target)
        } else if (shouldScrollForNewItem) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val handleWidth = if (maxWidth <= 360.dp) 38.dp else 42.dp

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DragReorderColumn(
                items = day.exercises,
                itemId = ExerciseDraft::id,
                itemLabel = ExerciseDraft::name,
                scrollState = scrollState,
                viewport = viewport,
                spacing = 10.dp,
                enabled = true,
                modifier = Modifier.onGloballyPositioned { coords ->
                    val vp = viewport()
                    if (coords.isAttached && vp?.isAttached == true) {
                        listTopInScroll = (vp.localPositionOf(coords, Offset.Zero).y + scrollState.value).toInt()
                    }
                },
                onDragStart = {
                    focus.clearFocus()
                    onCollapseExpanded()
                },
                onMove = onMove,
            ) { exercise, _, isDragging, handle, itemModifier ->
                ExerciseEditorCard(
                    exercise = exercise,
                    handleWidth = handleWidth,
                    expanded = expandedExerciseId == exercise.id,
                    isDragging = isDragging,
                    alternatingWeeks = alternatingWeeks,
                    lightWeekRule = lightWeekRule,
                    showErrors = showErrors,
                    handle = handle,
                    modifier = itemModifier.onPlaced { itemTops[exercise.id] = it.positionInParent().y.toInt() },
                    onToggle = {
                        focus.clearFocus()
                        onToggleExpanded(exercise.id)
                    },
                    onChange = { change -> onChange(exercise.id, change) },
                    onChangeLightDistanceUnit = { unit -> onChangeLightDistanceUnit(exercise.id, unit) },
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
                )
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
    handleWidth: Dp,
    expanded: Boolean,
    isDragging: Boolean,
    alternatingWeeks: Boolean,
    lightWeekRule: LightWeekRule,
    showErrors: Boolean,
    handle: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onChange: ((ExerciseDraft) -> ExerciseDraft) -> Unit,
    onChangeLightDistanceUnit: (DistanceDisplayUnit) -> Unit,
    onResetLightToRule: () -> Unit,
    onEnableManualLight: () -> Unit,
    onReplace: () -> Unit,
    onDelete: () -> Unit,
) {
    var heavyResetTick by remember(exercise.id, exercise.type) { mutableIntStateOf(0) }
    var lightResetTick by remember(exercise.id, exercise.type) { mutableIntStateOf(0) }
    val lightSnapshot = Triple(exercise.lightSets, exercise.lightTarget, exercise.lightTargetMax)
    val lightAutoSync = remember(exercise.id, exercise.type) { LightFieldSyncState(lightSnapshot) }
    if (!exercise.lightManualOverride && lightSnapshot != lightAutoSync.lastSnapshot) {
        lightAutoSync.lastSnapshot = lightSnapshot
        lightAutoSync.version += 1
    } else if (exercise.lightManualOverride) {
        lightAutoSync.lastSnapshot = lightSnapshot
    }
    val heavyResetKey = Triple(exercise.id, exercise.type, heavyResetTick)
    val lightResetKey = Triple(exercise.id, exercise.type, lightAutoSync.version + lightResetTick)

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
        modifier = modifier
            .fillMaxWidth()
            .testTag("exercise-card-${exercise.id}"),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                handle(
                    Modifier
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
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(36.dp),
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

                        if (exercise.type == ExerciseType.WEIGHT_AND_REPS || exercise.type == ExerciseType.REPS) {
                            val is8To12Active = exercise.repsMode == RepsTargetMode.RANGE &&
                                exercise.target.trim() == "8" &&
                                exercise.targetMax.trim() == "12"
                            RepsModeBar(
                                selectedMode = exercise.repsMode,
                                is8To12Active = is8To12Active,
                                onSelectMode = { mode ->
                                    heavyResetTick += 1
                                    if (exercise.lightManualOverride) {
                                        lightResetTick += 1
                                    }
                                    onChange { current ->
                                        val updatedHeavy = when (mode) {
                                            RepsTargetMode.NONE -> current.copy(
                                                repsMode = mode,
                                                target = "",
                                                targetMax = "",
                                            )
                                            RepsTargetMode.EXACT -> current.copy(
                                                repsMode = mode,
                                                targetMax = "",
                                            )
                                            RepsTargetMode.RANGE -> current.copy(repsMode = mode)
                                        }
                                        if (!updatedHeavy.lightManualOverride) {
                                            updatedHeavy
                                        } else {
                                            when (mode) {
                                                RepsTargetMode.NONE -> updatedHeavy.copy(
                                                    lightRepsMode = mode,
                                                    lightTarget = "",
                                                    lightTargetMax = "",
                                                )
                                                RepsTargetMode.EXACT -> updatedHeavy.copy(
                                                    lightRepsMode = mode,
                                                    lightTargetMax = "",
                                                )
                                                RepsTargetMode.RANGE -> updatedHeavy.copy(lightRepsMode = mode)
                                            }
                                        }
                                    }
                                },
                                onApply8To12Preset = {
                                    heavyResetTick += 1
                                    onChange {
                                        it.copy(repsMode = RepsTargetMode.RANGE, target = "8", targetMax = "12")
                                    }
                                },
                            )
                        }

                        TargetWeekBlock(
                            style = TargetBlockStyle(
                                headerLabel = if (alternatingWeeks) "Тяжёлая неделя" else null,
                                lampKind = if (alternatingWeeks) LoadLampKind.Heavy else null,
                                badgeLabel = null,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                dashedBorder = false,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                showResetChip = false,
                            ),
                            side = TargetSideDraft(
                                type = exercise.type,
                                resetKey = heavyResetKey,
                                sets = exercise.sets,
                                target = exercise.target,
                                targetMax = exercise.targetMax,
                                repsMode = exercise.repsMode,
                                distanceUnit = exercise.distanceUnit,
                                validation = exercise.heavyValidation,
                                isHeavy = true,
                            ),
                            showErrors = showErrors,
                            callbacks = TargetSideCallbacks(
                                onSetsChange = { v -> onChange { it.copy(sets = v) } },
                                onTargetChange = { v -> onChange { it.copy(target = v) } },
                                onTargetMaxChange = { v -> onChange { it.copy(targetMax = v) } },
                                onProgrammaticTargetChange = { v ->
                                    heavyResetTick += 1
                                    onChange { it.copy(target = v) }
                                },
                                onActivateRepsTarget = {
                                    heavyResetTick += 1
                                    onChange { it.copy(repsMode = RepsTargetMode.EXACT, targetMax = "") }
                                },
                                onDistanceUnitChange = { unit -> onChange { it.copy(distanceUnit = unit) } },
                            ),
                        )

                        if (alternatingWeeks) {
                            if (!exercise.progressionEnabled && !exercise.lightManualOverride) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .dashedBorder(1.dp, FittyTheme.colors.loadLightBorder, 12.dp),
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
                                            onClick = {
                                                lightResetTick += 1
                                                onEnableManualLight()
                                            },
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .dashedBorder(1.dp, FittyTheme.colors.loadLightBorder, 12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LoadLamp(LoadLampKind.PlannedLight)
                                        Text(
                                            text = "Лёгкая неделя: авторасчёт на паузе — исправь тяжёлую цель.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                TargetWeekBlock(
                                    style = TargetBlockStyle(
                                        headerLabel = "Лёгкая неделя",
                                        lampKind = LoadLampKind.PlannedLight,
                                        badgeLabel = if (lightWeekRule == LightWeekRule.MANUAL || exercise.lightManualOverride) {
                                            "вручную"
                                        } else {
                                            "авто"
                                        },
                                        borderColor = if (exercise.lightManualOverride) {
                                            FittyTheme.colors.loadLight
                                        } else {
                                            FittyTheme.colors.loadLightBorder
                                        },
                                        dashedBorder = !exercise.lightManualOverride,
                                        containerColor = FittyTheme.colors.loadLightContainer,
                                        showResetChip = exercise.lightManualOverride && lightWeekRule != LightWeekRule.MANUAL,
                                        hintText = exercise.lightHint?.let { hint ->
                                            when (hint) {
                                                LightWeekHint.LOWER_WEIGHT_BY_FEEL -> "Снизь вес по ощущениям"
                                                LightWeekHint.EASIER_BY_FEEL -> "Выполни легче по ощущениям"
                                            }
                                        },
                                    ),
                                    side = TargetSideDraft(
                                        type = exercise.type,
                                        resetKey = lightResetKey,
                                        sets = exercise.lightSets,
                                        target = exercise.lightTarget,
                                        targetMax = exercise.lightTargetMax,
                                        repsMode = exercise.lightRepsMode,
                                        distanceUnit = exercise.lightDistanceUnit,
                                        validation = exercise.lightValidation,
                                        isHeavy = false,
                                    ),
                                    showErrors = showErrors,
                                    callbacks = TargetSideCallbacks(
                                        onSetsChange = { v ->
                                            onChange { it.copy(lightManualOverride = true, lightSets = v) }
                                        },
                                        onTargetChange = { v ->
                                            onChange { it.copy(lightManualOverride = true, lightTarget = v) }
                                        },
                                        onTargetMaxChange = { v ->
                                            onChange { it.copy(lightManualOverride = true, lightTargetMax = v) }
                                        },
                                        onProgrammaticTargetChange = { v ->
                                            lightResetTick += 1
                                            onChange { it.copy(lightManualOverride = true, lightTarget = v) }
                                        },
                                        onActivateRepsTarget = {
                                            lightResetTick += 1
                                            onChange {
                                                it.copy(
                                                    lightManualOverride = true,
                                                    lightRepsMode = RepsTargetMode.EXACT,
                                                    lightTargetMax = "",
                                                )
                                            }
                                        },
                                        onDistanceUnitChange = { unit ->
                                            lightResetTick += 1
                                            onChangeLightDistanceUnit(unit)
                                        },
                                        onReset = {
                                            lightResetTick += 1
                                            onResetLightToRule()
                                        },
                                    ),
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
            SummaryLoadPill(
                lampKind = LoadLampKind.Heavy,
                text = heavyText ?: "Без цели",
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                dashed = false,
            )
            Text(
                text = "→",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SummaryLoadPill(
                lampKind = LoadLampKind.PlannedLight,
                text = "${lightGoalText ?: "Без цели"}$suffix",
                containerColor = FittyTheme.colors.loadLightContainer,
                contentColor = FittyTheme.colors.onLoadLightContainer,
                borderColor = if (exercise.lightManualOverride) {
                    FittyTheme.colors.loadLight
                } else {
                    FittyTheme.colors.loadLightBorder
                },
                dashed = !exercise.lightManualOverride,
            )
        }
    }
}

@Composable
private fun SummaryLoadPill(
    lampKind: LoadLampKind,
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    dashed: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = if (dashed) null else BorderStroke(1.dp, borderColor),
        modifier = if (dashed) Modifier.dashedBorder(1.dp, borderColor, 12.dp) else Modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LoadLamp(lampKind)
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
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
private fun RepsModeBar(
    selectedMode: RepsTargetMode,
    is8To12Active: Boolean,
    onSelectMode: (RepsTargetMode) -> Unit,
    onApply8To12Preset: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SegmentedModeItem(
                    label = "Точно",
                    selected = selectedMode == RepsTargetMode.EXACT,
                    modifier = Modifier.weight(1f),
                ) { onSelectMode(RepsTargetMode.EXACT) }
                SegmentedModeItem(
                    label = "Диапазон",
                    selected = selectedMode == RepsTargetMode.RANGE,
                    modifier = Modifier.weight(1f),
                ) { onSelectMode(RepsTargetMode.RANGE) }
                SegmentedModeItem(
                    label = "Без цели",
                    selected = selectedMode == RepsTargetMode.NONE,
                    modifier = Modifier.weight(1f),
                ) { onSelectMode(RepsTargetMode.NONE) }
            }
        }
        Surface(
            onClick = onApply8To12Preset,
            shape = MaterialTheme.shapes.small,
            color = if (is8To12Active) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            border = BorderStroke(
                1.dp,
                if (is8To12Active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    FittyTheme.colors.primaryBorder
                },
            ),
            modifier = Modifier
                .width(56.dp)
                .height(34.dp)
                .testTag("preset-8-12-heavy"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "8–12",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (is8To12Active) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SegmentedModeItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraSmall,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, FittyTheme.colors.primaryBorder) else null,
        modifier = modifier.height(30.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else FittyTheme.colors.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatDurationDisplay(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "Без цели"
    val seconds = trimmed.toIntOrNull() ?: return trimmed
    if (seconds < 0) return trimmed
    val mins = (seconds / 60).toString().padStart(2, '0')
    val secs = (seconds % 60).toString().padStart(2, '0')
    return "$mins:$secs"
}

@Composable
private fun TargetWeekBlock(
    style: TargetBlockStyle,
    side: TargetSideDraft,
    showErrors: Boolean,
    callbacks: TargetSideCallbacks,
) {
    val surfaceModifier = Modifier
        .fillMaxWidth()
        .then(
            if (style.dashedBorder) Modifier.dashedBorder(1.dp, style.borderColor, 12.dp) else Modifier,
        )
    Surface(
        shape = MaterialTheme.shapes.small,
        color = style.containerColor,
        border = if (style.dashedBorder) null else BorderStroke(1.dp, style.borderColor),
        modifier = surfaceModifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (style.headerLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        style.lampKind?.let { LoadLamp(it) }
                        Text(
                            text = style.headerLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (style.showResetChip) {
                        TextButton(
                            onClick = callbacks.onReset,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 28.dp),
                        ) {
                            Text(
                                text = "↺ Сбросить к правилу",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.loadLight,
                            )
                        }
                    } else if (style.badgeLabel != null) {
                        val isManualBadge = style.badgeLabel == "вручную"
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (isManualBadge) {
                                FittyTheme.colors.loadLight
                            } else {
                                FittyTheme.colors.loadLight.copy(alpha = 0.14f)
                            },
                        ) {
                            Text(
                                text = style.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isManualBadge) {
                                    MaterialTheme.colorScheme.background
                                } else {
                                    FittyTheme.colors.onLoadLightContainer
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (side.type == ExerciseType.DURATION) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModeChip(
                        label = "Без цели",
                        selected = side.target.isBlank(),
                        modifier = Modifier.testTag(
                            if (side.isHeavy) "duration-none-heavy" else "duration-none-light",
                        ),
                    ) {
                        callbacks.onProgrammaticTargetChange("")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (side.isHeavy) "target-input-row-heavy" else "target-input-row-light"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val setsWeight = if (side.type == ExerciseType.DURATION) 0.35f else 0.9f
                DraftTextField(
                    value = side.sets,
                    resetKey = side.resetKey,
                    onValueChange = callbacks.onSetsChange,
                    label = { Text("Подходы", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    compact = true,
                    isError = !side.validation.sets.isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(setsWeight)
                        .testTag(if (side.isHeavy) "recommendation-sets" else "light-sets"),
                )

                when (side.type) {
                    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> {
                        when (side.repsMode) {
                            RepsTargetMode.EXACT -> {
                                DraftTextField(
                                    value = side.target,
                                    resetKey = side.resetKey,
                                    onValueChange = callbacks.onTargetChange,
                                    label = { Text(side.type.measureLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    compact = true,
                                    isError = !side.validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag(
                                            if (side.isHeavy) "recommendation-${side.type.measureTag}" else "light-target",
                                        ),
                                )
                            }
                            RepsTargetMode.RANGE -> {
                                DraftTextField(
                                    value = side.target,
                                    resetKey = side.resetKey,
                                    onValueChange = callbacks.onTargetChange,
                                    label = { Text("От", maxLines = 1) },
                                    singleLine = true,
                                    compact = true,
                                    isError = !side.validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(0.55f)
                                        .testTag(if (side.isHeavy) "heavy-range-min" else "light-range-min"),
                                )
                                DraftTextField(
                                    value = side.targetMax,
                                    resetKey = side.resetKey,
                                    onValueChange = callbacks.onTargetMaxChange,
                                    label = { Text("До", maxLines = 1) },
                                    singleLine = true,
                                    compact = true,
                                    isError = !side.validation.goal.isValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(0.55f)
                                        .testTag(if (side.isHeavy) "heavy-range-max" else "light-range-max"),
                                )
                            }
                            RepsTargetMode.NONE -> {
                                Column(
                                    modifier = Modifier.weight(1.1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Целевые повторы",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Surface(
                                        onClick = callbacks.onActivateRepsTarget,
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.background,
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Без цели · задать",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = FittyTheme.colors.textDim,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ExerciseType.DURATION -> {
                        val currentSec = side.target.trim().toIntOrNull() ?: 0
                        Column(
                            modifier = Modifier.weight(0.65f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Длительность (шаг 5 с)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!side.validation.goal.isValid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    onClick = {
                                        val next = if (currentSec <= MIN_DURATION_SECONDS) {
                                            ""
                                        } else {
                                            (currentSec - DURATION_STEP_SECONDS).toString()
                                        }
                                        callbacks.onProgrammaticTargetChange(next)
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 40.dp)
                                        .testTag(
                                            if (side.isHeavy) "duration-minus-heavy" else "duration-minus-light",
                                        ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "−",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (!side.validation.goal.isValid) {
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)
                                    } else {
                                        MaterialTheme.colorScheme.background
                                    },
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (!side.validation.goal.isValid) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .semantics(mergeDescendants = true) {}
                                        .testTag(
                                            if (side.isHeavy) "recommendation-${side.type.measureTag}" else "light-target",
                                        ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = formatDurationDisplay(side.target),
                                            style = if (side.target.isBlank()) {
                                                MaterialTheme.typography.bodySmall
                                            } else {
                                                MaterialTheme.typography.titleMedium
                                            },
                                            color = if (side.target.isBlank()) {
                                                FittyTheme.colors.textDim
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        val next = if (currentSec < MIN_DURATION_SECONDS) {
                                            MIN_DURATION_SECONDS
                                        } else {
                                            currentSec + DURATION_STEP_SECONDS
                                        }
                                        callbacks.onProgrammaticTargetChange(next.toString())
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 40.dp)
                                        .testTag(
                                            if (side.isHeavy) "duration-plus-heavy" else "duration-plus-light",
                                        ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "+",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ExerciseType.DISTANCE -> {
                        DraftTextField(
                            value = side.target,
                            resetKey = side.resetKey,
                            onValueChange = callbacks.onTargetChange,
                            label = {
                                Text(
                                    if (side.distanceUnit == DistanceDisplayUnit.METERS) "Дистанция, м" else "Дистанция, км",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            compact = true,
                            isError = !side.validation.goal.isValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag(
                                    if (side.isHeavy) "recommendation-${side.type.measureTag}" else "light-target",
                                ),
                        )
                        EditorDistanceUnitToggle(
                            selected = side.distanceUnit,
                            isLight = !side.isHeavy,
                            onSelect = callbacks.onDistanceUnitChange,
                            metersTestTag = if (side.isHeavy) "distance-unit-m-heavy" else "distance-unit-m-light",
                            kilometersTestTag = if (side.isHeavy) "distance-unit-km-heavy" else "distance-unit-km-light",
                        )
                    }
                }
            }

            if (style.hintText != null) {
                Text(
                    text = style.hintText,
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onLoadLightContainer,
                )
            }

            val errorMessage = (side.validation.sets.error ?: side.validation.goal.error)?.message()
            if (errorMessage != null && (showErrors || !side.validation.isValid)) {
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
private fun EditorDistanceUnitToggle(
    selected: DistanceDisplayUnit,
    isLight: Boolean,
    onSelect: (DistanceDisplayUnit) -> Unit,
    metersTestTag: String,
    kilometersTestTag: String,
    modifier: Modifier = Modifier,
) {
    val segmentWidth = 38.dp
    val segmentHeight = 30.dp
    val segmentGap = 2.dp
    val pillOffset by animateDpAsState(
        targetValue = if (selected == DistanceDisplayUnit.KILOMETERS) segmentWidth + segmentGap else 0.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "editor-distance-unit-pill",
    )
    val activeBg = if (isLight) FittyTheme.colors.loadLight else MaterialTheme.colorScheme.primary
    val activeFg = if (isLight) FittyTheme.colors.onLoadLight else MaterialTheme.colorScheme.onPrimary

    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.padding(3.dp)) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .size(width = segmentWidth, height = segmentHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(activeBg),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(segmentGap)) {
                val options = listOf(
                    Triple(DistanceDisplayUnit.METERS, "м", metersTestTag),
                    Triple(DistanceDisplayUnit.KILOMETERS, "км", kilometersTestTag),
                )
                options.forEach { (unit, label, tag) ->
                    val isSelected = unit == selected
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(durationMillis = 180),
                        label = "editor-distance-unit-text-${unit.name}",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = segmentWidth, height = segmentHeight)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { onSelect(unit) },
                            )
                            .testTag(tag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp,
                            ),
                            color = textColor,
                            maxLines = 1,
                        )
                    }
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
