package com.delaynore.fitty.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.DayOfWeek
import kotlin.math.abs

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
    var scrollRequestSeq by remember { mutableIntStateOf(0) }
    var pendingScrollToZone by remember { mutableStateOf<Pair<MuscleMapZone, Int>?>(null) }

    val onSelectFacing: (MuscleMapFacing) -> Unit = { target ->
        facing = target
        cameraState = cameraState.copy(
            yawDegrees = shortestYawTarget(cameraState.yawDegrees, target),
            animateYaw = true,
        )
    }
    val onCameraChange: (MuscleMapCameraState) -> Unit = { next ->
        cameraState = next
        facing = facingForYaw(next.yawDegrees)
    }
    val onSelectZoneFromViewport: (String) -> Unit = { nodeName ->
        val zone = MuscleMapZone.entries.firstOrNull { it.gltfNodeName == nodeName }
        if (zone != null) {
            selectedZone = zone
            expandedZone = zone
            onSelectFacing(zone.preferredFacing)
            val rating = state.muscleMapRating
            if (rating != null && rating.entries.any { it.zone == zone }) {
                if (filterMuscleMapRating(rating, ratingFilter).none { it.zone == zone }) {
                    ratingFilter = MuscleMapRatingFilter.ALL
                }
                scrollRequestSeq++
                pendingScrollToZone = zone to scrollRequestSeq
            }
        }
    }
    val onZoomIn: () -> Unit = {
        cameraState = cameraState.copy(
            zoom = (cameraState.zoom + MUSCLE_MAP_ZOOM_STEP).coerceIn(
                MUSCLE_MAP_MIN_ZOOM,
                MUSCLE_MAP_MAX_ZOOM,
            ),
        )
    }
    val onZoomOut: () -> Unit = {
        val nextZoom = (cameraState.zoom - MUSCLE_MAP_ZOOM_STEP).coerceIn(
            MUSCLE_MAP_MIN_ZOOM,
            MUSCLE_MAP_MAX_ZOOM,
        )
        cameraState = cameraState.copy(
            zoom = nextZoom,
            verticalPan = if (nextZoom <= 1f) 0f else cameraState.verticalPan,
        )
    }
    val onReset: () -> Unit = {
        facing = MuscleMapFacing.FRONT
        cameraState = MuscleMapCameraState(
            yawDegrees = shortestYawTarget(cameraState.yawDegrees, MuscleMapFacing.FRONT),
            zoom = 1f,
            verticalPan = 0f,
            animateYaw = true,
        )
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
                isViewportActive = !isFullscreen,
                onNodePicked = onSelectZoneFromViewport,
                onCameraChange = onCameraChange,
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
                    pendingScrollToZone = pendingScrollToZone,
                    onScrollHandled = { handled ->
                        if (pendingScrollToZone == handled) {
                            pendingScrollToZone = null
                        }
                    },
                    onSelectFilter = { next ->
                        ratingFilter = next
                        expandedZone = null
                        selectedZone = null
                    },
                    onToggleZone = { zone ->
                        if (expandedZone == zone) {
                            expandedZone = null
                            selectedZone = null
                        } else {
                            selectedZone = zone
                            expandedZone = zone
                            onSelectFacing(zone.preferredFacing)
                        }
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
                        isFullscreen = true,
                        onNodePicked = onSelectZoneFromViewport,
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
                .testTag("muscle-map-back")
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .semantics {
                    role = Role.Button
                    contentDescription = "Назад"
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    FittyGlyph(FittyIcon.Back, size = 20.dp)
                }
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
                HeaderChevronButton(
                    contentDescription = "Предыдущая неделя",
                    enabled = true,
                    mirror = true,
                    onClick = onPreviousWeek,
                )
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HeaderChevronButton(
                    contentDescription = "Следующая неделя",
                    enabled = canGoNextWeek,
                    mirror = false,
                    onClick = onNextWeek,
                )
            }
        }
    }
}

@Composable
private fun HeaderChevronButton(
    contentDescription: String,
    enabled: Boolean,
    mirror: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            FittyGlyph(
                icon = FittyIcon.ChevronRight,
                size = 18.dp,
                modifier = if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier,
            )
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
    isViewportActive: Boolean,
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
            if (isViewportActive) {
                InteractiveViewportBox(
                    zoneLoads = zoneLoads,
                    facing = facing,
                    cameraState = cameraState,
                    selectedZone = selectedZone,
                    isFullscreen = false,
                    onNodePicked = onNodePicked,
                    onCameraChange = onCameraChange,
                    muscleMapViewport = muscleMapViewport,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.medium),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize())
            }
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
    isFullscreen: Boolean,
    onNodePicked: (String) -> Unit,
    onCameraChange: (MuscleMapCameraState) -> Unit,
    muscleMapViewport: InteractiveMuscleMapViewportSlot,
    modifier: Modifier = Modifier,
) {
    val currentCameraState by rememberUpdatedState(cameraState)
    val currentOnCameraChange by rememberUpdatedState(onCameraChange)
    val currentIsFullscreen by rememberUpdatedState(isFullscreen)
    val pickController = remember { MuscleMapPickController() }

    Box(modifier = modifier.clipToBounds()) {
        CompositionLocalProvider(LocalMuscleMapPickController provides pickController) {
            muscleMapViewport(
                zoneLoads,
                facing,
                cameraState,
                selectedZone,
                onNodePicked,
                Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedTo3D = false
                        var yieldedToScroll = false
                        var hadMultiTouch = false
                        var lastPos = down.position

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                if (!lockedTo3D && !yieldedToScroll && !hadMultiTouch) {
                                    pickController.pick(
                                        x = lastPos.x,
                                        y = lastPos.y,
                                        width = size.width,
                                        height = size.height,
                                    )
                                }
                                break
                            }

                            val viewportWidth = size.width.coerceAtLeast(1).toFloat()
                            val viewportHeight = size.height.coerceAtLeast(1).toFloat()

                            if (pressed.size > 1) {
                                hadMultiTouch = true
                                lockedTo3D = true
                                val zoomChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                val current = currentCameraState
                                val nextZoom = (current.zoom * zoomChange).coerceIn(
                                    MUSCLE_MAP_MIN_ZOOM,
                                    MUSCLE_MAP_MAX_ZOOM,
                                )
                                val nextPan = if (nextZoom > 1.02f) {
                                    val panDelta = (pan.y / viewportHeight) * (1.8f / nextZoom)
                                    (current.verticalPan + panDelta).coerceIn(
                                        -MUSCLE_MAP_MAX_VERTICAL_PAN,
                                        MUSCLE_MAP_MAX_VERTICAL_PAN,
                                    )
                                } else {
                                    0f
                                }
                                currentOnCameraChange(
                                    current.copy(
                                        zoom = nextZoom,
                                        verticalPan = nextPan,
                                        animateYaw = false,
                                    ),
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            val change = pressed.first()
                            lastPos = change.position
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!lockedTo3D && !yieldedToScroll) {
                                val dist = kotlin.math.hypot(totalDx, totalDy)
                                if (dist > touchSlop) {
                                    val isZoomed = currentCameraState.zoom > 1.02f
                                    if (abs(totalDx) >= abs(totalDy) || isZoomed || currentIsFullscreen) {
                                        lockedTo3D = true
                                    } else {
                                        yieldedToScroll = true
                                    }
                                }
                            }

                            if (lockedTo3D) {
                                val current = currentCameraState
                                val degreesPerWidth = if (currentIsFullscreen) 160f else 220f
                                val zoomDamp = 1f / (0.65f + 0.35f * current.zoom)
                                val nextYaw = current.yawDegrees +
                                    (delta.x / viewportWidth) * degreesPerWidth * zoomDamp
                                val nextPan = if (current.zoom > 1.02f) {
                                    val panDelta = (delta.y / viewportHeight) * (1.8f / current.zoom)
                                    (current.verticalPan + panDelta).coerceIn(
                                        -MUSCLE_MAP_MAX_VERTICAL_PAN,
                                        MUSCLE_MAP_MAX_VERTICAL_PAN,
                                    )
                                } else {
                                    current.verticalPan
                                }
                                currentOnCameraChange(
                                    current.copy(
                                        yawDegrees = nextYaw,
                                        verticalPan = nextPan,
                                        animateYaw = false,
                                    ),
                                )
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    }
                },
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
        MuscleMapFacingToggle(
            facing = facing,
            onSelectFacing = onSelectFacing,
            modifier = Modifier.align(Alignment.TopStart),
        )

        ViewportControlButton(
            icon = if (isFullscreen) FittyIcon.Collapse else FittyIcon.Expand,
            contentDescription = if (isFullscreen) "Свернуть" else "На весь экран",
            tag = if (isFullscreen) "muscle-map-fullscreen-close" else "muscle-map-fullscreen-open",
            onClick = onToggleFullscreen,
            modifier = Modifier.align(Alignment.TopEnd),
        )

        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ViewportControlButton(
                icon = FittyIcon.Plus,
                contentDescription = "Приблизить",
                tag = "muscle-map-zoom-in",
                onClick = onZoomIn,
            )
            ViewportControlButton(
                icon = FittyIcon.Minus,
                contentDescription = "Отдалить",
                tag = "muscle-map-zoom-out",
                onClick = onZoomOut,
            )
            ViewportControlButton(
                icon = FittyIcon.Reset,
                contentDescription = "Сбросить вид",
                tag = "muscle-map-reset",
                onClick = onReset,
            )
        }
    }
}

@Composable
private fun ViewportControlButton(
    icon: FittyIcon,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(40.dp)
            .testTag(tag)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, FittyTheme.colors.surfaceDivider),
    ) {
        Box(contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                FittyGlyph(icon = icon, size = 18.dp)
            }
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
    pendingScrollToZone: Pair<MuscleMapZone, Int>?,
    onScrollHandled: (Pair<MuscleMapZone, Int>) -> Unit,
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
                                    color = FittyTheme.colors.surfaceDivider,
                                )
                            }
                            MuscleMapRatingRow(
                                entry = entry,
                                filter = filter,
                                expanded = expandedZone == entry.zone,
                                scrollRequest = pendingScrollToZone?.takeIf { it.first == entry.zone },
                                onScrollHandled = onScrollHandled,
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
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "rating-filter-bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "rating-filter-fg",
    )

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
    scrollRequest: Pair<MuscleMapZone, Int>?,
    onScrollHandled: (Pair<MuscleMapZone, Int>) -> Unit,
    onToggle: () -> Unit,
    onOpenExerciseDetails: (String) -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val currentOnScrollHandled by rememberUpdatedState(onScrollHandled)

    LaunchedEffect(scrollRequest) {
        val request = scrollRequest ?: return@LaunchedEffect
        bringIntoViewRequester.bringIntoView()
        currentOnScrollHandled(request)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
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
                    .background(FittyTheme.colors.colorFor(entry.loadLevel)),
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
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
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
