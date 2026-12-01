package com.example.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * True when the user disabled animations (Developer options / Accessibility "Remove animations").
 * Decorative motion (parallax, pulses, typewriter, shakes) must be skipped in that case.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Slides/fades content in every time [key] changes (e.g. a new quiz question).
 * Animation values are read only inside graphicsLayer, so no recomposition per frame.
 */
@Composable
fun Modifier.enterOnKeyChange(key: Any?): Modifier {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(1f) }
    val isFirst = remember { booleanArrayOf(true) }
    LaunchedEffect(key) {
        if (isFirst[0]) {
            isFirst[0] = false
            return@LaunchedEffect
        }
        if (reduced) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = 0.35f + 0.65f * p
        translationX = (1f - p) * 56.dp.toPx()
    }
}

/** Imperative horizontal "no" shake, e.g. for a wrong answer. */
class ShakeController {
    internal val offset = Animatable(0f)

    suspend fun shake() {
        offset.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = 420
                -14f at 50
                14f at 110
                -10f at 170
                10f at 230
                -5f at 300
                5f at 360
            }
        )
    }
}

@Composable
fun rememberShakeController(): ShakeController = remember { ShakeController() }

fun Modifier.shake(controller: ShakeController): Modifier =
    this.graphicsLayer { translationX = controller.offset.value.dp.toPx() }

/**
 * Small celebratory hop (positive) or wobble (negative) when [trigger] changes.
 * Used to make the in-world character react to the learner's answer.
 */
@Composable
fun Modifier.reactOnChange(trigger: Any?, positive: Boolean?): Modifier {
    val reduced = rememberReducedMotion()
    val hop = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (reduced || positive == null) return@LaunchedEffect
        if (positive) {
            hop.snapTo(0f)
            hop.animateTo(-18f, spring(stiffness = Spring.StiffnessHigh))
            hop.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        } else {
            tilt.animateTo(
                0f,
                keyframes {
                    durationMillis = 460
                    -6f at 80
                    6f at 180
                    -3f at 280
                    3f at 370
                }
            )
        }
    }
    return this.graphicsLayer {
        translationY = hop.value.dp.toPx()
        rotationZ = tilt.value
    }
}
