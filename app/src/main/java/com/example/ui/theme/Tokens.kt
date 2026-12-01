package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * HablaYa design tokens. New UI should use these instead of ad-hoc dp values and durations,
 * so spacing rhythm and motion stay consistent across screens.
 */
object HySpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Horizontal screen gutter. */
    val gutter = 16.dp
}

object HySize {
    /** Minimum accessible touch target. */
    val touchTarget = 48.dp
    val iconSm = 16.dp
    val iconMd = 20.dp
    val iconLg = 28.dp
    val pathNode = 76.dp
    val pathNodeActive = 88.dp
}

object HyMotion {
    const val SHORT_MS = 150
    const val MEDIUM_MS = 280
    const val LONG_MS = 450

    /** Delay between staggered items (stars, list entries). */
    const val STAGGER_MS = 160

    /** Playful but controlled bounce for rewards and confirmations. */
    fun <T> bouncy() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Calm settle for layout/position changes. */
    fun <T> settle() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}
