package com.delaynore.fitty.ui.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.ui.theme.FittyTheme
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.Scene
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes

internal enum class MuscleMapFacing {
    FRONT,
    BACK,
}

internal typealias MuscleMapViewportSlot = @Composable (
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    modifier: Modifier,
) -> Unit

@Composable
internal fun MuscleMapViewport(
    zoneLoads: Map<MuscleMapZone, MuscleLoadLevel>,
    facing: MuscleMapFacing,
    modifier: Modifier = Modifier,
) {
    val engine = rememberEngine()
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

    LaunchedEffect(modelNode, facing) {
        val node = modelNode ?: return@LaunchedEffect
        node.rotation = Float3(
            x = 0f,
            y = if (facing == MuscleMapFacing.FRONT) 0f else 180f,
            z = 0f,
        )
    }

    LaunchedEffect(modelNode, zoneLoads, neutralColor, lowColor, moderateColor, highColor, assistingColor) {
        val node = modelNode ?: return@LaunchedEffect
        val asset = node.modelInstance.asset
        val renderableManager = engine.renderableManager
        val zonesByNodeName = MuscleMapZone.entries.associateBy { it.gltfNodeName }

        for (entity in asset.entities) {
            val name = asset.getName(entity) ?: continue
            val targetColor = when {
                name == "BODY_BASE" -> neutralColor
                else -> {
                    val zone = zonesByNodeName[name] ?: continue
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
                val linear = targetColor.convert(ColorSpaces.LinearSrgb)
                val material = renderableManager.getMaterialInstanceAt(renderable, 0)
                material.setParameter(
                    "baseColorFactor",
                    floatArrayOf(linear.red, linear.green, linear.blue, 1f),
                )
            }
        }
    }

    val childNodes = rememberNodes {
        modelNode?.let(::add)
    }

    Scene(
        modifier = modifier,
        engine = engine,
        modelLoader = modelLoader,
        cameraNode = cameraNode,
        childNodes = childNodes,
        isOpaque = false,
    )
}
