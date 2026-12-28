package com.autolinekazahstan.aismartfon

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.sceneview.ModelNode
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.math.Position

/**
 * Native GLB character viewport.
 *
 * Character assets must be exported as glTF 2.0 / GLB with a skin skeleton and
 * named animation clips. Facial expressions are exported as morph-target
 * animation tracks in those same clips (for example Idle, Listening,
 * Thinking and Speaking). SceneView/Filament plays those tracks on-device.
 */
@Composable
internal fun Agent3DScene(
    assetPath: String,
    animationName: String,
    modifier: Modifier = Modifier
) {
    SceneView(modifier = modifier) {
        rememberModelInstance(modelLoader, assetPath)?.let { model ->
            ModelNode(
                modelInstance = model,
                scaleToUnits = 1.75f,
                centerOrigin = Position(x = 0f, y = -1f, z = 0f),
                autoAnimate = false,
                animationName = animationName,
                animationLoop = true,
                animationSpeed = 1f
            )
        }
    }
}
