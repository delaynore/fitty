package com.delaynore.fitty.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.MuscleExerciseRole
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapExerciseEntry
import com.delaynore.fitty.domain.MuscleMapFacing
import com.delaynore.fitty.domain.MuscleMapRatingEntry
import com.delaynore.fitty.domain.MuscleMapRatingFilter
import com.delaynore.fitty.domain.MuscleMapRatingSummary
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.filterMuscleMapRating
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.DayOfWeek

private const val MIN_ZOOM = 0.75f
private const val MAX_ZOOM = 2.5f
private const val ZOOM_STEP = 0.25f

@Composable
internal fun MuscleMapScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
    onOpenExerciseDetails: (String) -> Unit = {},
    initialSelectedZone: MuscleMapZone? = null,
    muscleMapViewport: InteractiveMuscleMapViewportSlot = { zoneLoads, facing, cameraState, selectedZone, onNodePicked, modifier ->
        MuscleMapViewport(
            zoneLoads = zoneLoads,
            facing = facing,
            modifier = modifier,
            cameraState = cameraState,
            selectedZone = selectedZone,
            onNodePicked = onNodePicked,
        )
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MuscleMapContent(
        state = state,
        onBack = onBack,
        onPreviousWeek = viewModel::selectPreviousWeek,
        onNextWeek = viewModel::selectNextWeek,
        onOpenExerciseDetails = onOpenExerciseDetails,
        initialSelectedZone = initialSelectedZone,
        muscleMapViewport = muscleMapViewport,
    )
}

@Composable
internal fun MuscleMapContent(
    state: AnalyticsUiState,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onOpenExerciseDetails: (String) -> Unit = {},
    initialSelectedZone: MuscleMapZone? = null,
    muscleMapViewport: InteractiveMuscleMapViewportSlot,
) {
    val initialFacing = initialSelectedZone?.preferredFacing ?: MuscleMapFacing.FRONT
    var facing by remember(initialSelectedZone) { mutableStateOf(initialFacing) }
    var cameraState by remember(initialSelectedZone) {
        mutableStateOf(
            MuscleMapCameraState(
                yawDegrees = if (initialFacing == MuscleMapFacing.FRONT) 0f else 180f,
            ),
        )
    }
    var isFullscreen by remember { mutableStateOf(false) }
    var ratingFilter by remember { mutableStateOf(MuscleMapRatingFilter.ALL) }
    var selectedZone by remember(initialSelectedZone) { mutableStateOf(initialSelectedZone) }
    var expandedZone by remember(initialSelectedZone) { mutableStateOf(initialSelectedZone) }

    val onSelectFacing: (MuscleMapFacing) -> Unit = { target ->
        facing = target
        cameraState = cameraState.copy(
            yawDegrees = if (target == MuscleMapFacing.FRONT) 0f else 180f,
        )
    }
    val onSelectZoneFromViewport: (String) -> Unit = { nodeName ->
        val zone = MuscleMapZone.entries.firstOrNull { it.gltfNodeName == nodeName }
        if (zone != null) {
            selectedZone = zone
            expandedZone = zone
            onSelectFacing(zone.preferredFacing)
        }
    }
    val onZoomIn: () -> Unit = {
        cameraState = cameraState.copy(
            zoom = (cameraState.zoom + ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM),
        )
    }
    val onZoomOut: () -> Unit = {
        val nextZoom = (cameraState.zoom - ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)
        cameraState = cameraState.copy(
            zoom = nextZoom,
            verticalPan = if (nextZoom <= 1f) 0f else cameraState.verticalPan,
        )
    }
    val onReset: () -> Unit = {
        facing = MuscleMapFacing.FRONT
        cameraState = MuscleMapCameraState()
    }

    val hasWorkouts = state.weeklySummary?.let { !it.isEmpty } == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MuscleMapHeader(
            rangeLabel = formatWeeklyRangeLabel(state.selectedWeekStart),
            canGoNextWeek = state.canGoNextWeek,
            onBack = onBack,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
        )

        if (!state.isLoading && !hasWorkouts) {
            MuscleMapEmptyState(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            MuscleMapViewportCard(
                zoneLoads = state.muscleMapZones,
                facing = facing,
                cameraState = cameraState,
                selectedZone = selectedZone,
                onNodePicked = onSelectZoneFromViewport,
                onCameraChange = { next ->
                    cameraState = next
                    val normalizedYaw = ((next.yawDegrees % 360f) + 360f) % 360f
                    facing = if (normalizedYaw in 90f..270f) {
                        MuscleMapFacing.BACK
                    } else {
                        MuscleMapFacing.FRONT
                    }
                },
                onSelectFacing = onSelectFacing,
                onZoomIn = onZoomIn,
                onZoomOut = onZoomOut,
                onReset = onReset,
                onOpenFullscreen = { isFullscreen = true },
                muscleMapViewport = muscleMapViewport,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
            )

            MuscleMapLegend(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("muscle-map-legend"),
            )

            state.muscleMapRating?.let { rating ->
                MuscleMapRatingSection(
                    rating = rating,
                    filter = ratingFilter,
                    expandedZone = expandedZone,
                    onSelectFilter = { next ->
                        ratingFilter = next
                        expandedZone = null
                    },
                    onToggleZone = { zone ->
                        selectedZone = zone
                        expandedZone = if (expandedZone == zone) null else zone
                        onSelectFacing(zone.preferredFacing)
                    },
                    onOpenExerciseDetails = onOpenExerciseDetails,
                )
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BackHandler { isFullscreen = false }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    InteractiveViewportBox(
                        zoneLoads = state.muscleMapZones,
                        facing = facing,
                        cameraState = cameraState,
                        selectedZone = selectedZone,
                        onNodePicked = onSelectZoneFromViewport,
                        onCameraChange = { next ->
                            cameraState = next
                            val normalizedYaw = ((next.yawDegrees % 360f) + 360f) % 360f
                            facing = if (normalizedYaw in 90f..270f) {
                                MuscleMapFacing.BACK
                            } else {
                                MuscleMapFacing.FRONT
                            }
                        },
                        muscleMapViewport = muscleMapViewport,
                        modifier = Modifier.fillMaxSize(),
                    )
                    MuscleMapControlOverlay(
                        facing = facing,
                        onSelectFacing = onSelectFacing,
                        onZoomIn = onZoomIn,
                        onZoomOut = onZoomOut,
                        onReset = onReset,
                        isFullscreen = true,
                        onToggleFullscreen = { isFullscreen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleMapHeader(
    rangeLabel: String,
    canGoNextWeek: Boolean,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .testTag("muscle-map-back"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = "Назад" },
            ) {
                Text(
                    text = "←",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("muscle-map-week-bar"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPreviousWeek,
                    modifier = Modifier.semantics { contentDescription = "Предыдущая неделя" },
                ) {
                    Text(
                        text = "‹",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = onNextWeek,
                    enabled = canGoNextWeek,
                    modifier = Modifier.semantics { contentDescription = "Следующая неделя" },
                ) {
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (canGoNextWeek) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleMapEmptyState(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Нет тренировок за период",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MuscleMapViewportCard(
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    cameraState: MuscleMapCameraState,
    selectedZone: MuscleMapZone?,
    onNodePicked: (String) -> Unit,
    onCameraChange: (MuscleMapCameraState) -> Unit,
    onSelectFacing: (MuscleMapFacing) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    onOpenFullscreen: () -> Unit,
    muscleMapViewport: InteractiveMuscleMapViewportSlot,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            InteractiveViewportBox(
                zoneLoads = zoneLoads,
                facing = facing,
                cameraState = cameraState,
                selectedZone = selectedZone,
                onNodePicked = onNodePicked,
                onCameraChange = onCameraChange,
                muscleMapViewport = muscleMapViewport,
                modifier = Modifier.fillMaxSize(),
            )
            MuscleMapControlOverlay(
                facing = facing,
                onSelectFacing = onSelectFacing,
                onZoomIn = onZoomIn,
                onZoomOut = onZoomOut,
                onReset = onReset,
                isFullscreen = false,
                onToggleFullscreen = onOpenFullscreen,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun InteractiveViewportBox(
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    cameraState: MuscleMapCameraState,
    selectedZone: MuscleMapZone?,
    onNodePicked: (String) -> Unit,
    onCameraChange: (MuscleMapCameraState) -> Unit,
    muscleMapViewport: InteractiveMuscleMapViewportSlot,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.pointerInput(cameraState) {
            detectTransformGestures { _, pan, zoomChange, _ ->
                val nextZoom = (cameraState.zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val nextYaw = cameraState.yawDegrees + pan.x * 0.45f
                val nextPan = if (nextZoom > 1f) {
                    (cameraState.verticalPan - pan.y * 0.002f).coerceIn(-0.7f, 0.7f)
                } else {
                    0f
                }
                onCameraChange(
                    cameraState.copy(
                        yawDegrees = nextYaw,
                        zoom = nextZoom,
                        verticalPan = nextPan,
                    ),
                )
            }
        },
    ) {
        muscleMapViewport(
            zoneLoads,
            facing,
            cameraState,
            selectedZone,
            onNodePicked,
            Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun MuscleMapControlOverlay(
    facing: MuscleMapFacing,
    onSelectFacing: (MuscleMapFacing) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ViewportFacingPill(
                label = "Спереди",
                selected = facing == MuscleMapFacing.FRONT,
                tag = "muscle-map-facing-front",
                onClick = { onSelectFacing(MuscleMapFacing.FRONT) },
            )
            ViewportFacingPill(
                label = "Сзади",
                selected = facing == MuscleMapFacing.BACK,
                tag = "muscle-map-facing-back",
                onClick = { onSelectFacing(MuscleMapFacing.BACK) },
            )
        }

        ViewportControlButton(
            label = if (isFullscreen) "⤡" else "⤢",
            tag = if (isFullscreen) "muscle-map-fullscreen-close" else "muscle-map-fullscreen-open",
            onClick = onToggleFullscreen,
            modifier = Modifier.align(Alignment.TopEnd),
        )

        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ViewportControlButton(
                label = "＋",
                tag = "muscle-map-zoom-in",
                onClick = onZoomIn,
            )
            ViewportControlButton(
                label = "－",
                tag = "muscle-map-zoom-out",
                onClick = onZoomOut,
            )
            ViewportControlButton(
                label = "⟲",
                tag = "muscle-map-reset",
                onClick = onReset,
            )
        }
    }
}

@Composable
private fun ViewportFacingPill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "viewport-facing-bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "viewport-facing-fg",
    )
    Box(
        modifier = Modifier
            .testTag(tag)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
            .semantics {
                this.role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}

@Composable
private fun ViewportControlButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(36.dp)
            .testTag(tag)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleMapLegend(modifier: Modifier = Modifier) {
    val items = listOf(
        "0" to FittyTheme.colors.muscleLoadNeutral,
        "1–3" to FittyTheme.colors.muscleLoadLow,
        "4–7" to FittyTheme.colors.muscleLoadModerate,
        "8+" to FittyTheme.colors.muscleLoadHigh,
        "вспомогательные" to FittyTheme.colors.muscleLoadAssisting,
    )

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { (label, color) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleMapRatingSection(
    rating: MuscleMapRatingSummary,
    filter: MuscleMapRatingFilter,
    expandedZone: MuscleMapZone?,
    onSelectFilter: (MuscleMapRatingFilter) -> Unit,
    onToggleZone: (MuscleMapZone) -> Unit,
    onOpenExerciseDetails: (String) -> Unit,
) {
    val filteredEntries = remember(rating, filter) {
        filterMuscleMapRating(rating, filter)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rating.entries.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("muscle-map-rating-card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                        .animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Рейтинг групп мышц",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RatingFilterPill(
                            label = "Все",
                            selected = filter == MuscleMapRatingFilter.ALL,
                            onClick = { onSelectFilter(MuscleMapRatingFilter.ALL) },
                            testTag = "rating-filter-all",
                        )
                        RatingFilterPill(
                            label = "Прямые",
                            selected = filter == MuscleMapRatingFilter.PRIMARY,
                            onClick = { onSelectFilter(MuscleMapRatingFilter.PRIMARY) },
                            testTag = "rating-filter-primary",
                        )
                        RatingFilterPill(
                            label = "Вспом.",
                            selected = filter == MuscleMapRatingFilter.ASSISTING,
                            onClick = { onSelectFilter(MuscleMapRatingFilter.ASSISTING) },
                            testTag = "rating-filter-assisting",
                        )
                    }

                    if (filteredEntries.isEmpty()) {
                        Text(
                            text = "Нет групп мышц для выбранного фильтра",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        filteredEntries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            MuscleMapRatingRow(
                                entry = entry,
                                filter = filter,
                                expanded = expandedZone == entry.zone,
                                onToggle = { onToggleZone(entry.zone) },
                                onOpenExerciseDetails = onOpenExerciseDetails,
                            )
                        }
                    }
                }
            }
        }

        if (rating.hasUnmarkedStrengthExercises) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("muscle-map-unmarked-row"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Без группы мышц",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (rating.hasDistanceExercises) {
            Text(
                text = "Упражнения типа Distance учтены в итогах недели вне карты мышц.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .testTag("muscle-map-distance-footnote"),
            )
        }
    }
}

@Composable
private fun RatingFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MuscleMapRatingRow(
    entry: MuscleMapRatingEntry,
    filter: MuscleMapRatingFilter,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenExerciseDetails: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rating-row-${entry.zone.name}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(loadLevelColor(entry.loadLevel)),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = zoneDisplayName(entry.zone),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.exercises.size} упр. · ${formatWeekdays(entry.weekdays)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filter != MuscleMapRatingFilter.ASSISTING) {
                    Text(
                        text = "${entry.primarySets} осн.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (filter != MuscleMapRatingFilter.PRIMARY && entry.assistingSets > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "+${entry.assistingSets} всп.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, bottom = 4.dp)
                    .testTag("rating-exercises-${entry.zone.name}"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entry.exercises.forEach { exercise ->
                    MuscleMapInlineExerciseRow(
                        exercise = exercise,
                        onClick = {
                            exercise.exerciseId?.let(onOpenExerciseDetails)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleMapInlineExerciseRow(
    exercise: MuscleMapExerciseEntry,
    onClick: () -> Unit,
) {
    val clickableModifier = if (exercise.exerciseId != null) {
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("rating-exercise-${exercise.exerciseId ?: exercise.exerciseName}-${exercise.role.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = exercise.exerciseName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatWeekdays(exercise.weekdays),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if (exercise.role == MuscleExerciseRole.PRIMARY) "осн." else "всп.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun loadLevelColor(level: MuscleLoadLevel): Color = when (level) {
    MuscleLoadLevel.HIGH -> FittyTheme.colors.muscleLoadHigh
    MuscleLoadLevel.MODERATE -> FittyTheme.colors.muscleLoadModerate
    MuscleLoadLevel.LOW -> FittyTheme.colors.muscleLoadLow
    MuscleLoadLevel.ASSISTING_ONLY -> FittyTheme.colors.muscleLoadAssisting
    MuscleLoadLevel.NEUTRAL -> FittyTheme.colors.muscleLoadNeutral
}

private fun zoneDisplayName(zone: MuscleMapZone): String = when (zone) {
    MuscleMapZone.ABS -> "Пресс"
    MuscleMapZone.BACK -> "Спина"
    MuscleMapZone.BICEPS -> "Бицепсы"
    MuscleMapZone.CALVES -> "Икры"
    MuscleMapZone.CHEST -> "Грудь"
    MuscleMapZone.FOREARMS -> "Предплечья"
    MuscleMapZone.GLUTES -> "Ягодицы"
    MuscleMapZone.HAMSTRINGS -> "Задняя поверхность бедра"
    MuscleMapZone.HIP_FLEXORS -> "Сгибатели бедра"
    MuscleMapZone.LOWER_BACK -> "Поясница"
    MuscleMapZone.QUADRICEPS -> "Квадрицепсы"
    MuscleMapZone.SHOULDERS -> "Плечи"
    MuscleMapZone.TRICEPS -> "Трицепсы"
    MuscleMapZone.UPPER_TRAPS -> "Верх трапеции"
}

private fun formatWeekdays(days: List<DayOfWeek>): String =
    days.joinToString(", ") { day ->
        when (day) {
            DayOfWeek.MONDAY -> "Пн"
            DayOfWeek.TUESDAY -> "Вт"
            DayOfWeek.WEDNESDAY -> "Ср"
            DayOfWeek.THURSDAY -> "Чт"
            DayOfWeek.FRIDAY -> "Пт"
            DayOfWeek.SATURDAY -> "Сб"
            DayOfWeek.SUNDAY -> "Вс"
        }
    }
