package com.delaynore.fitty.ui.analytics

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapFacing
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.ui.theme.FittyExtendedColors
import com.delaynore.fitty.ui.theme.FittyTheme
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.Scene
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberView
import kotlin.math.hypot

internal const val MUSCLE_MAP_MIN_ZOOM = 0.75f
internal const val MUSCLE_MAP_MAX_ZOOM = 2.5f
internal const val MUSCLE_MAP_ZOOM_STEP = 0.25f
internal const val MUSCLE_MAP_MAX_VERTICAL_PAN = 0.7f

internal data class MuscleMapCameraState(
    val yawDegrees: Float = 0f,
    val zoom: Float = 1f,
    val verticalPan: Float = 0f,
)

internal fun facingForYaw(yawDegrees: Float): MuscleMapFacing {
    val normalizedYaw = ((yawDegrees % 360f) + 360f) % 360f
    return if (normalizedYaw in 90f..270f) {
        MuscleMapFacing.BACK
    } else {
        MuscleMapFacing.FRONT
    }
}

internal fun FittyExtendedColors.colorFor(level: MuscleLoadLevel): Color = when (level) {
    MuscleLoadLevel.HIGH -> muscleLoadHigh
    MuscleLoadLevel.MODERATE -> muscleLoadModerate
    MuscleLoadLevel.LOW -> muscleLoadLow
    MuscleLoadLevel.ASSISTING_ONLY -> muscleLoadAssisting
    MuscleLoadLevel.NEUTRAL -> muscleLoadNeutral
}

@Composable
internal fun MuscleMapFacingToggle(
    facing: MuscleMapFacing,
    onSelectFacing: (MuscleMapFacing) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MuscleMapFacingPill(
            label = "Спереди",
            selected = facing == MuscleMapFacing.FRONT,
            tag = "muscle-map-facing-front",
            onClick = { onSelectFacing(MuscleMapFacing.FRONT) },
        )
        MuscleMapFacingPill(
            label = "Сзади",
            selected = facing == MuscleMapFacing.BACK,
            tag = "muscle-map-facing-back",
            onClick = { onSelectFacing(MuscleMapFacing.BACK) },
        )
    }
}

@Composable
private fun MuscleMapFacingPill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "muscle-map-facing-bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "muscle-map-facing-fg",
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
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal typealias MuscleMapViewportSlot = @Composable (
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    modifier: Modifier,
) -> Unit

internal typealias InteractiveMuscleMapViewportSlot = @Composable (
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    cameraState: MuscleMapCameraState,
    selectedZone: MuscleMapZone?,
    onNodePicked: (String) -> Unit,
    modifier: Modifier,
) -> Unit

@Composable
internal fun MuscleMapViewport(
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    modifier: Modifier = Modifier,
    cameraState: MuscleMapCameraState = MuscleMapCameraState(
        yawDegrees = if (facing == MuscleMapFacing.FRONT) 0f else 180f,
    ),
    selectedZone: MuscleMapZone? = null,
    onNodePicked: ((String) -> Unit)? = null,
) {
    val engine = rememberEngine()
    val view = rememberView(engine)
    val modelLoader = rememberModelLoader(engine)
    val cameraNode = rememberCameraNode(engine) {
        position = Float3(x = 0f, y = 0.05f, z = 2.5f)
        lookAt(Float3(x = 0f, y = 0f, z = 0f))
    }
    val childNodes = rememberNodes()
    var modelNode by remember { mutableStateOf<ModelNode?>(null) }

    LaunchedEffect(modelLoader) {
        val instance = modelLoader.createModelInstance(assetFileLocation = "good-15.glb")
        val node = ModelNode(
            modelInstance = instance,
            scaleToUnits = 1.8f,
        )
        modelNode?.let { previous ->
            childNodes.remove(previous)
            previous.destroy()
        }
        childNodes.add(node)
        modelNode = node
    }

    val fittyColors = FittyTheme.colors
    val currentOnNodePicked by rememberUpdatedState(onNodePicked)
    val animatedYaw by animateFloatAsState(
        targetValue = cameraState.yawDegrees,
        animationSpec = tween(durationMillis = 280),
        label = "muscleMapYaw",
    )

    SideEffect {
        modelNode?.rotation = Float3(
            x = 0f,
            y = animatedYaw,
            z = 0f,
        )
        val clampedZoom = cameraState.zoom.coerceIn(MUSCLE_MAP_MIN_ZOOM, MUSCLE_MAP_MAX_ZOOM)
        val clampedPan = cameraState.verticalPan.coerceIn(
            -MUSCLE_MAP_MAX_VERTICAL_PAN,
            MUSCLE_MAP_MAX_VERTICAL_PAN,
        )
        cameraNode.position = Float3(x = 0f, y = 0.05f + clampedPan, z = 2.5f / clampedZoom)
        cameraNode.lookAt(Float3(x = 0f, y = clampedPan, z = 0f))
    }

    LaunchedEffect(
        modelNode,
        zoneLoads,
        selectedZone,
        fittyColors,
    ) {
        val node = modelNode ?: return@LaunchedEffect
        val asset = node.modelInstance.asset
        val renderableManager = engine.renderableManager
        val zonesByNodeName = MuscleMapZone.entries.associateBy { it.gltfNodeName }

        for (entity in asset.entities) {
            val name = asset.getName(entity) ?: continue
            var isSelected = false
            val baseColor = when {
                name == "BODY_BASE" -> fittyColors.muscleLoadNeutral
                else -> {
                    val zone = zonesByNodeName[name] ?: continue
                    isSelected = zone == selectedZone
                    fittyColors.colorFor(zoneLoads[zone] ?: MuscleLoadLevel.NEUTRAL)
                }
            }
            val renderable = renderableManager.getInstance(entity)
            if (renderable != 0) {
                val linear = baseColor.convert(ColorSpaces.LinearSrgb)
                val factor = if (isSelected) 0.38f else 0f
                val r = linear.red + (1f - linear.red) * factor
                val g = linear.green + (1f - linear.green) * factor
                val b = linear.blue + (1f - linear.blue) * factor
                val material = renderableManager.getMaterialInstanceAt(renderable, 0)
                material.setParameter("baseColorFactor", r, g, b, 1f)
            }
        }
    }

    val context = LocalContext.current
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }
    val tapTracker = remember { TapPickTracker() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    Scene(
        modifier = modifier,
        engine = engine,
        view = view,
        modelLoader = modelLoader,
        cameraNode = cameraNode,
        cameraManipulator = null,
        childNodes = childNodes,
        isOpaque = false,
        onTouchEvent = { event, _ ->
            val onPick = currentOnNodePicked
            if (onPick != null && tapTracker.onTouchEvent(event, touchSlop)) {
                val viewport = view.viewport
                if (viewport.width > 0 && viewport.height > 0) {
                    val pickX = event.x.toInt().coerceIn(0, viewport.width - 1)
                    val pickY = (viewport.height - 1 - event.y.toInt()).coerceIn(0, viewport.height - 1)
                    view.pick(pickX, pickY, mainHandler) { result ->
                        val asset = modelNode?.modelInstance?.asset ?: return@pick
                        val nodeName = asset.getName(result.renderable) ?: return@pick
                        currentOnNodePicked?.invoke(nodeName)
                    }
                }
            }
            false
        },
    )
}

private class TapPickTracker {
    private var downX = 0f
    private var downY = 0f
    private var pointerId = MotionEvent.INVALID_POINTER_ID
    private var isTapCandidate = false

    fun onTouchEvent(event: MotionEvent, touchSlop: Float): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                pointerId = event.getPointerId(0)
                isTapCandidate = true
            }
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_CANCEL,
            -> {
                isTapCandidate = false
                pointerId = MotionEvent.INVALID_POINTER_ID
            }
            MotionEvent.ACTION_MOVE -> {
                if (isTapCandidate && event.pointerCount == 1 && event.getPointerId(0) == pointerId) {
                    if (hypot(event.x - downX, event.y - downY) > touchSlop) {
                        isTapCandidate = false
                    }
                } else {
                    isTapCandidate = false
                }
            }
            MotionEvent.ACTION_UP -> {
                val shouldPick = isTapCandidate &&
                    event.pointerCount == 1 &&
                    event.getPointerId(0) == pointerId &&
                    hypot(event.x - downX, event.y - downY) <= touchSlop
                isTapCandidate = false
                pointerId = MotionEvent.INVALID_POINTER_ID
                return shouldPick
            }
        }
        return false
    }
}
