package com.delaynore.fitty.ui.analytics

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapFacing
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.ui.theme.FittyTheme
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.Scene
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberView

internal data class MuscleMapCameraState(
    val yawDegrees: Float = 0f,
    val zoom: Float = 1f,
    val verticalPan: Float = 0f,
)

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
    onNodePicked: (String) -> Unit = {},
) {
    val engine = rememberEngine()
    val view = rememberView(engine)
    val modelLoader = rememberModelLoader(engine)
    val cameraNode = rememberCameraNode(engine) {
        position = Float3(x = 0f, y = 0.05f, z = 2.5f)
        lookAt(Float3(x = 0f, y = 0f, z = 0f))
    }

    var modelNode by remember { mutableStateOf<ModelNode?>(null) }

    LaunchedEffect(modelLoader) {
        val instance = modelLoader.createModelInstance(assetFileLocation = "good-15.glb")
        modelNode = ModelNode(
            modelInstance = instance,
            scaleToUnits = 1.8f,
        )
    }

    val neutralColor = FittyTheme.colors.muscleLoadNeutral
    val lowColor = FittyTheme.colors.muscleLoadLow
    val moderateColor = FittyTheme.colors.muscleLoadModerate
    val highColor = FittyTheme.colors.muscleLoadHigh
    val assistingColor = FittyTheme.colors.muscleLoadAssisting
    val currentOnNodePicked by rememberUpdatedState(onNodePicked)
    val animatedYaw by animateFloatAsState(
        targetValue = cameraState.yawDegrees,
        animationSpec = tween(durationMillis = 280),
        label = "muscleMapYaw",
    )

    LaunchedEffect(modelNode, animatedYaw) {
        val node = modelNode ?: return@LaunchedEffect
        node.rotation = Float3(
            x = 0f,
            y = animatedYaw,
            z = 0f,
        )
    }

    LaunchedEffect(cameraNode, cameraState.zoom, cameraState.verticalPan) {
        val clampedZoom = cameraState.zoom.coerceIn(0.75f, 2.5f)
        val z = 2.5f / clampedZoom
        val y = 0.05f + cameraState.verticalPan.coerceIn(-0.7f, 0.7f)
        cameraNode.position = Float3(x = 0f, y = y, z = z)
        cameraNode.lookAt(Float3(x = 0f, y = cameraState.verticalPan.coerceIn(-0.7f, 0.7f), z = 0f))
    }

    LaunchedEffect(
        modelNode,
        zoneLoads,
        selectedZone,
        neutralColor,
        lowColor,
        moderateColor,
        highColor,
        assistingColor,
    ) {
        val node = modelNode ?: return@LaunchedEffect
        val asset = node.modelInstance.asset
        val renderableManager = engine.renderableManager
        val zonesByNodeName = MuscleMapZone.entries.associateBy { it.gltfNodeName }

        for (entity in asset.entities) {
            val name = asset.getName(entity) ?: continue
            var isSelected = false
            val baseColor = when {
                name == "BODY_BASE" -> neutralColor
                else -> {
                    val zone = zonesByNodeName[name] ?: continue
                    isSelected = zone == selectedZone
                    when (zoneLoads[zone] ?: MuscleLoadLevel.NEUTRAL) {
                        MuscleLoadLevel.NEUTRAL -> neutralColor
                        MuscleLoadLevel.LOW -> lowColor
                        MuscleLoadLevel.MODERATE -> moderateColor
                        MuscleLoadLevel.HIGH -> highColor
                        MuscleLoadLevel.ASSISTING_ONLY -> assistingColor
                    }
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
                material.setParameter(
                    "baseColorFactor",
                    floatArrayOf(r, g, b, 1f),
                )
            }
        }
    }

    val childNodes = rememberNodes {
        modelNode?.let(::add)
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    Scene(
        modifier = modifier,
        engine = engine,
        view = view,
        modelLoader = modelLoader,
        cameraNode = cameraNode,
        childNodes = childNodes,
        isOpaque = false,
        onTouchEvent = { event, _ ->
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                view.pick(event.x.toInt(), event.y.toInt(), mainHandler) { result ->
                    val asset = modelNode?.modelInstance?.asset ?: return@pick
                    val nodeName = asset.getName(result.renderable) ?: return@pick
                    currentOnNodePicked(nodeName)
                }
            }
            false
        },
    )
}
