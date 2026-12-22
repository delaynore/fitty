package com.delaynore.fitty.ui.analytics

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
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
import io.github.sceneview.SceneView
import io.github.sceneview.SurfaceType
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberView

internal const val MUSCLE_MAP_MIN_ZOOM = 0.8f
internal const val MUSCLE_MAP_MAX_ZOOM = 2.4f
internal const val MUSCLE_MAP_ZOOM_STEP = 0.25f
internal const val MUSCLE_MAP_MAX_VERTICAL_PAN = 0.65f
private const val MUSCLE_MAP_BASE_CAMERA_Z = 3.2f
private const val MUSCLE_MAP_MODEL_SCALE_UNITS = 1.65f

internal data class MuscleMapCameraState(
    val yawDegrees: Float = 0f,
    val zoom: Float = 1f,
    val verticalPan: Float = 0f,
    val animateYaw: Boolean = false,
)

internal class MuscleMapPickController {
    var onPickRequest: ((x: Float, y: Float, width: Int, height: Int) -> Unit)? = null

    fun pick(x: Float, y: Float, width: Int, height: Int) {
        onPickRequest?.invoke(x, y, width, height)
    }
}

internal class MuscleMapPickSession(
    private val resolveNodeName: (Int) -> String?,
    private val onNodePicked: (String) -> Unit,
) {
    private var disposed = false

    val isDisposed: Boolean
        get() = disposed

    fun handlePickResult(renderable: Int) {
        if (disposed || renderable == 0) return
        val nodeName = resolveNodeName(renderable) ?: return
        onNodePicked(nodeName)
    }

    fun dispose() {
        disposed = true
    }
}

internal val LocalMuscleMapPickController = compositionLocalOf<MuscleMapPickController?> { null }

internal fun facingForYaw(yawDegrees: Float): MuscleMapFacing {
    val normalizedYaw = ((yawDegrees % 360f) + 360f) % 360f
    return if (normalizedYaw in 90f..270f) {
        MuscleMapFacing.BACK
    } else {
        MuscleMapFacing.FRONT
    }
}

internal fun shortestYawTarget(currentYaw: Float, targetFacing: MuscleMapFacing): Float {
    val desiredMod = if (targetFacing == MuscleMapFacing.FRONT) 0f else 180f
    val currentMod = ((currentYaw % 360f) + 360f) % 360f
    var delta = desiredMod - currentMod
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return currentYaw + delta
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
        animateYaw = true,
    ),
    selectedZone: MuscleMapZone? = null,
    onNodePicked: ((String) -> Unit)? = null,
) {
    val engine = rememberEngine()
    val view = rememberView(engine)
    val modelLoader = rememberModelLoader(engine)
    val cameraNode = rememberCameraNode(engine) {
        position = Float3(x = 0f, y = 0f, z = MUSCLE_MAP_BASE_CAMERA_Z)
        lookAt(Float3(x = 0f, y = 0f, z = 0f))
    }
    var modelInstance by remember { mutableStateOf<com.google.android.filament.gltfio.FilamentInstance?>(null) }

    LaunchedEffect(modelLoader) {
        modelInstance = modelLoader.createModelInstance(assetFileLocation = "good-15.glb")
    }

    val fittyColors = FittyTheme.colors
    val currentOnNodePicked by rememberUpdatedState(onNodePicked)
    val yawAnimatable = remember { Animatable(cameraState.yawDegrees) }

    LaunchedEffect(cameraState.yawDegrees, cameraState.animateYaw) {
        if (cameraState.animateYaw) {
            yawAnimatable.animateTo(
                targetValue = cameraState.yawDegrees,
                animationSpec = tween(durationMillis = 260),
            )
        } else {
            yawAnimatable.snapTo(cameraState.yawDegrees)
        }
    }

    val displayedYaw = yawAnimatable.value

    SideEffect {
        val clampedZoom = cameraState.zoom.coerceIn(MUSCLE_MAP_MIN_ZOOM, MUSCLE_MAP_MAX_ZOOM)
        val clampedPan = cameraState.verticalPan.coerceIn(
            -MUSCLE_MAP_MAX_VERTICAL_PAN,
            MUSCLE_MAP_MAX_VERTICAL_PAN,
        )
        cameraNode.position = Float3(
            x = 0f,
            y = clampedPan,
            z = MUSCLE_MAP_BASE_CAMERA_Z / clampedZoom,
        )
        cameraNode.lookAt(Float3(x = 0f, y = clampedPan, z = 0f))
    }

    LaunchedEffect(
        modelInstance,
        zoneLoads,
        selectedZone,
        fittyColors,
    ) {
        val instance = modelInstance ?: return@LaunchedEffect
        val asset = instance.asset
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

    val pickController = LocalMuscleMapPickController.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(pickController, view, modelInstance) {
        val instance = modelInstance ?: return@DisposableEffect onDispose {}
        val asset = instance.asset
        val pickSession = MuscleMapPickSession(
            resolveNodeName = { renderable -> asset.getName(renderable) },
            onNodePicked = { nodeName -> currentOnNodePicked?.invoke(nodeName) },
        )
        val handler: (Float, Float, Int, Int) -> Unit = { x, y, boxW, boxH ->
            if (!pickSession.isDisposed) {
                val viewport = view.viewport
                if (viewport.width > 0 && viewport.height > 0 && boxW > 0 && boxH > 0) {
                    val scaledX = (x / boxW * viewport.width).toInt().coerceIn(0, viewport.width - 1)
                    val scaledY = (y / boxH * viewport.height).toInt().coerceIn(0, viewport.height - 1)
                    val pickY = (viewport.height - 1 - scaledY).coerceIn(0, viewport.height - 1)
                    view.pick(scaledX, pickY, mainHandler) { result ->
                        pickSession.handlePickResult(result.renderable)
                    }
                }
            }
        }
        pickController?.onPickRequest = handler
        onDispose {
            pickSession.dispose()
            mainHandler.removeCallbacksAndMessages(null)
            if (pickController?.onPickRequest === handler) {
                pickController.onPickRequest = null
            }
        }
    }

    SceneView(
        modifier = modifier.clipToBounds(),
        surfaceType = SurfaceType.TextureSurface,
        engine = engine,
        view = view,
        modelLoader = modelLoader,
        cameraNode = cameraNode,
        cameraManipulator = null,
        isOpaque = false,
        disallowParentIntercept = false,
        onTouchEvent = { _, _ -> false },
    ) {
        val instance = modelInstance
        if (instance != null) {
            ModelNode(
                modelInstance = instance,
                scaleToUnits = MUSCLE_MAP_MODEL_SCALE_UNITS,
                centerOrigin = Float3(0f, 0f, 0f),
                rotation = Float3(0f, displayedYaw, 0f),
            )
        }
    }
}
