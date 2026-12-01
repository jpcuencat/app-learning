package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.motion.rememberReducedMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiPiece(
    val originX: Float,
    val angleRad: Float,
    val speed: Float,
    val spin: Float,
    val width: Float,
    val height: Float,
    val color: Color,
    val delay: Float
)

/**
 * One-shot confetti burst drawn on a single Canvas (no per-particle composables). Only the
 * draw phase reads the animation clock. Renders nothing when animations are disabled.
 */
@Composable
fun ConfettiBurst(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    pieceCount: Int = 90,
    durationMillis: Int = 2200,
    seed: Int = 7
) {
    if (rememberReducedMotion()) return
    val pieces = remember(seed, pieceCount, colors) {
        val rnd = Random(seed)
        List(pieceCount) {
            ConfettiPiece(
                originX = 0.35f + rnd.nextFloat() * 0.3f,
                // Upward fan (-160°..-20°)
                angleRad = Math.toRadians(-160.0 + rnd.nextDouble() * 140.0).toFloat(),
                speed = 0.55f + rnd.nextFloat() * 0.7f,
                spin = (rnd.nextFloat() - 0.5f) * 1080f,
                width = 8f + rnd.nextFloat() * 8f,
                height = 4f + rnd.nextFloat() * 6f,
                color = colors[rnd.nextInt(colors.size)],
                delay = rnd.nextFloat() * 0.15f
            )
        }
    }
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(durationMillis, easing = LinearEasing))
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val t0 = clock.value
        if (t0 >= 1f) return@Canvas
        val w = size.width
        val h = size.height
        pieces.forEach { p ->
            val t = ((t0 - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val v = p.speed * h
            val x = p.originX * w + cos(p.angleRad) * v * t * 0.8f
            // Launch upward from ~35% height, then gravity pulls down.
            val y = h * 0.35f + sin(p.angleRad) * v * t + 1.6f * h * t * t
            val alpha = if (t > 0.75f) (1f - t) / 0.25f else 1f
            rotate(degrees = p.spin * t, pivot = Offset(x, y)) {
                drawRect(
                    color = p.color.copy(alpha = alpha.coerceIn(0f, 1f)),
                    topLeft = Offset(x - p.width / 2, y - p.height / 2),
                    size = Size(p.width, p.height)
                )
            }
        }
    }
}
