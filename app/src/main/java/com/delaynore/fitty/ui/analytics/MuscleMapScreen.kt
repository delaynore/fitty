package com.delaynore.fitty.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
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
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.theme.FittyTheme

private const val MIN_ZOOM = 0.75f
private const val MAX_ZOOM = 2.5f
private const val ZOOM_STEP = 0.25f

@Composable
internal fun MuscleMapScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
    muscleMapViewport: InteractiveMuscleMapViewportSlot = { zoneLoads, facing, cameraState, modifier ->
        MuscleMapViewport(
            zoneLoads = zoneLoads,
            facing = facing,
            modifier = modifier,
            cameraState = cameraState,
        )
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MuscleMapContent(
        state = state,
        onBack = onBack,
        onPreviousWeek = viewModel::selectPreviousWeek,
        onNextWeek = viewModel::selectNextWeek,
        muscleMapViewport = muscleMapViewport,
    )
}

@Composable
internal fun MuscleMapContent(
    state: AnalyticsUiState,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    muscleMapViewport: InteractiveMuscleMapViewportSlot,
) {
    var facing by remember { mutableStateOf(MuscleMapFacing.FRONT) }
    var cameraState by remember { mutableStateOf(MuscleMapCameraState()) }
    var isFullscreen by remember { mutableStateOf(false) }

    val onSelectFacing: (MuscleMapFacing) -> Unit = { target ->
        facing = target
        cameraState = cameraState.copy(
            yawDegrees = if (target == MuscleMapFacing.FRONT) 0f else 180f,
        )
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
                    .weight(1f),
            )

            MuscleMapLegend(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("muscle-map-legend"),
            )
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
