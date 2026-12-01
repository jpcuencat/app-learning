package com.example.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.HabitTracker
import com.example.domain.SpacedRepetitionScheduler
import com.example.model.CefrLevel
import com.example.model.Lesson
import com.example.model.LessonProgressSummary
import com.example.ui.images.lessonImageRes
import com.example.ui.motion.rememberHaptics
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.theme.HyMotion
import com.example.ui.theme.HySize
import com.example.ui.theme.HySpacing
import com.example.ui.theme.LocalSemanticColors

private val ROW_HEIGHT = 168.dp

/** Horizontal position of each stop, as a fraction of the half-width from the center. */
private val ZIGZAG = floatArrayOf(0f, 0.55f, 0.2f, -0.5f, -0.15f, 0.45f)

private enum class StopState { COMPLETED, ACTIVE, OPEN, LOCKED }

/**
 * Vertical, winding learning path. Stops unlock in order; the drawn route fills up to the
 * furthest unlocked stop. When [celebrateLessonId] was just completed, the newly opened stop
 * pops in with a haptic and the completed one hops.
 */
@Composable
fun LearningPathMap(
    level: CefrLevel,
    levelLessons: List<Lesson>,
    progressMap: Map<String, LessonProgressSummary>,
    activeMissionId: String?,
    celebrateLessonId: String?,
    onCelebrationShown: () -> Unit,
    onInspectLesson: (Lesson) -> Unit,
    modifier: Modifier = Modifier
) {
    val completed = levelLessons.map { (progressMap[it.id]?.practiceCompletedCount ?: 0) > 0 }
    val sequential = remember(completed) { HabitTracker.unlockedIndices(completed) }
    // A stop the learner already started stays open even if it predates path gating.
    val unlocked = sequential + levelLessons.indices.filter {
        (progressMap[levelLessons[it].id]?.practiceTurnIndex ?: 0) > 0
    }
    val states = levelLessons.mapIndexed { i, lesson ->
        when {
            completed[i] -> StopState.COMPLETED
            lesson.id == activeMissionId && i in unlocked -> StopState.ACTIVE
            i in unlocked -> StopState.OPEN
            else -> StopState.LOCKED
        }
    }
    val furthestOpen = (states.indexOfLast { it != StopState.LOCKED }).coerceAtLeast(0)
    val earnedStars = levelLessons.sumOf { progressMap[it.id]?.starsEarned ?: 0 }

    // Which stop pops in: the one right after the lesson that was just completed.
    val celebrateIndex = levelLessons.indexOfFirst { it.id == celebrateLessonId }
    val popIndex = if (celebrateIndex >= 0) celebrateIndex + 1 else -1
    val haptics = rememberHaptics()
    LaunchedEffect(celebrateLessonId) {
        if (celebrateLessonId != null && celebrateIndex >= 0) {
            kotlinx.coroutines.delay(HyMotion.LONG_MS.toLong())
            haptics.success()
            // Consume only after the pop/hop animations below have had time to finish.
            kotlinx.coroutines.delay(HyMotion.LONG_MS * 3L)
            onCelebrationShown()
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ruta · ${level.fullBadge}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = level.descriptionEs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HySpacing.xs)
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(HySize.iconSm))
                    Text(
                        text = "$earnedStars/${levelLessons.size * 3}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(ROW_HEIGHT * levelLessons.size.coerceAtLeast(1))
        ) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val rowPx = with(density) { ROW_HEIGHT.toPx() }
            val nodeCenterYOffset = with(density) { (HySize.pathNodeActive / 2 + 8.dp).toPx() }
            val maxSwing = widthPx * 0.5f * 0.62f
            val centers = levelLessons.indices.map { i ->
                Offset(widthPx / 2 + ZIGZAG[i % ZIGZAG.size] * maxSwing, i * rowPx + nodeCenterYOffset)
            }

            RouteCanvas(
                centers = centers,
                progressToIndex = furthestOpen,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                fillColor = MaterialTheme.colorScheme.primary
            )

            levelLessons.forEachIndexed { i, lesson ->
                val xDp = with(density) { (centers[i].x).toDp() }
                val prevTitle = levelLessons.getOrNull(i - 1)?.mapStopLabelEs
                PathStop(
                    lesson = lesson,
                    progress = progressMap[lesson.id],
                    state = states[i],
                    lockedHintEs = prevTitle?.let { "Completa «$it» para abrir" } ?: "",
                    popIn = i == popIndex,
                    hop = i == celebrateIndex,
                    onClick = { onInspectLesson(lesson) },
                    modifier = Modifier
                        .offset(x = xDp - 70.dp, y = ROW_HEIGHT * i)
                        .width(140.dp)
                )
            }
        }
    }
}

@Composable
private fun RouteCanvas(
    centers: List<Offset>,
    progressToIndex: Int,
    trackColor: Color,
    fillColor: Color
) {
    if (centers.size < 2) return
    val reduced = rememberReducedMotion()
    val route = remember(centers) {
        Path().apply {
            moveTo(centers[0].x, centers[0].y)
            for (i in 1 until centers.size) {
                val a = centers[i - 1]
                val b = centers[i]
                val midY = (a.y + b.y) / 2
                cubicTo(a.x, midY, b.x, midY, b.x, b.y)
            }
        }
    }
    // Length of the route up to the furthest open stop, as a fraction of the whole route.
    val targetFraction = remember(centers, progressToIndex) {
        if (progressToIndex <= 0) 0f else {
            val partial = Path().apply {
                moveTo(centers[0].x, centers[0].y)
                for (i in 1..progressToIndex.coerceAtMost(centers.lastIndex)) {
                    val a = centers[i - 1]
                    val b = centers[i]
                    val midY = (a.y + b.y) / 2
                    cubicTo(a.x, midY, b.x, midY, b.x, b.y)
                }
            }
            val total = PathMeasure().apply { setPath(route, false) }.length
            val part = PathMeasure().apply { setPath(partial, false) }.length
            if (total <= 0f) 0f else part / total
        }
    }
    // Draws in from 0 on first show and animates forward when a new stop unlocks.
    val drawn = remember { Animatable(if (reduced) targetFraction else 0f) }
    LaunchedEffect(targetFraction) {
        if (reduced) drawn.snapTo(targetFraction)
        else drawn.animateTo(targetFraction, tween(900, easing = FastOutSlowInEasing))
    }
    val measure = remember(route) { PathMeasure().apply { setPath(route, false) } }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = 10.dp.toPx()
        drawPath(
            path = route,
            color = trackColor,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, width * 1.6f))
            )
        )
        val fraction = drawn.value
        if (fraction > 0f) {
            val segment = Path()
            measure.getSegment(0f, measure.length * fraction, segment, true)
            drawPath(path = segment, color = fillColor, style = Stroke(width = width, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun PathStop(
    lesson: Lesson,
    progress: LessonProgressSummary?,
    state: StopState,
    lockedHintEs: String,
    popIn: Boolean,
    hop: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val reduced = rememberReducedMotion()
    val stars = progress?.starsEarned ?: 0
    val reviewDue = state == StopState.COMPLETED && SpacedRepetitionScheduler.isReviewDue(progress?.nextReviewEpochDay)
    val hasTurnInProgress = (progress?.practiceTurnIndex ?: 0) > 0
    val isActive = state == StopState.ACTIVE
    val locked = state == StopState.LOCKED

    val ringColor = when {
        locked -> MaterialTheme.colorScheme.outlineVariant
        lesson.isBossMission -> MaterialTheme.colorScheme.tertiary
        state == StopState.COMPLETED -> semantic.success
        else -> MaterialTheme.colorScheme.primary
    }
    val status = when {
        locked -> "Bloqueada"
        hasTurnInProgress -> "Turno ${(progress?.practiceTurnIndex ?: 0) + 1}"
        reviewDue -> "Repasar hoy"
        isActive -> "¡Empieza!"
        state == StopState.COMPLETED -> "Lista"
        lesson.isBossMission -> "Jefe"
        else -> "${lesson.practice.turns.size} turnos"
    }

    // Unlock pop / completion hop (graphicsLayer only).
    val scale = remember { Animatable(if (popIn && !reduced) 0.4f else 1f) }
    val lift = remember { Animatable(0f) }
    LaunchedEffect(popIn, hop) {
        if (reduced || (!popIn && !hop)) {
            // Also covers an interrupted celebration: never leave the stop shrunk or lifted.
            if (scale.value != 1f) scale.snapTo(1f)
            if (lift.value != 0f) lift.snapTo(0f)
            return@LaunchedEffect
        }
        if (popIn) {
            kotlinx.coroutines.delay(HyMotion.LONG_MS.toLong())
            scale.animateTo(1f, HyMotion.bouncy())
        }
        if (hop) {
            lift.animateTo(-14f, tween(140))
            lift.animateTo(0f, HyMotion.bouncy())
        }
    }

    val nodeSize = if (isActive) HySize.pathNodeActive else HySize.pathNode
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationY = lift.value.dp.toPx()
            }
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = !locked, role = Role.Button, onClickLabel = "Abrir misión", onClick = onClick)
            .semantics(mergeDescendants = true) {
                stateDescription = if (locked) "Bloqueada. $lockedHintEs" else "$stars de 3 estrellas · $status"
                if (locked) disabled()
            }
            .padding(vertical = HySpacing.xs)
            .testTag("lesson_card_${lesson.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(HySpacing.xs)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(HySize.pathNodeActive + 8.dp)) {
            if (isActive) ActiveHalo(color = ringColor)
            Box(
                modifier = Modifier
                    .size(nodeSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(width = 4.dp, color = ringColor, shape = CircleShape)
                    .padding(4.dp)
            ) {
                Image(
                    painter = painterResource(id = lessonImageRes(lesson.imageKey)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (locked) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                    alpha = if (locked) 0.55f else 1f,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
                Surface(
                    shape = CircleShape,
                    color = ringColor,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                locked -> Icons.Filled.Lock
                                lesson.isBossMission -> Icons.Filled.EmojiEvents
                                state == StopState.COMPLETED -> Icons.Filled.CheckCircle
                                else -> Icons.Filled.PlayArrow
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Labels get the page background so the route line passes *behind* them.
        val labelBackdrop = Modifier
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(50))
            .padding(horizontal = 6.dp)
        if (!locked) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = labelBackdrop) {
                repeat(3) { idx ->
                    val earned = idx < stars
                    Icon(
                        imageVector = if (earned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (earned) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Text(
            text = lesson.mapStopLabelEs,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = labelBackdrop
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = when {
                locked -> MaterialTheme.colorScheme.surfaceVariant
                isActive || hasTurnInProgress -> MaterialTheme.colorScheme.primary
                reviewDue -> MaterialTheme.colorScheme.secondaryContainer
                lesson.isBossMission -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ) {
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = when {
                    locked -> MaterialTheme.colorScheme.onSurfaceVariant
                    isActive || hasTurnInProgress -> MaterialTheme.colorScheme.onPrimary
                    reviewDue -> MaterialTheme.colorScheme.onSecondaryContainer
                    lesson.isBossMission -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

/** Breathing halo behind the active stop (draw-phase only, off with reduced motion). */
@Composable
private fun ActiveHalo(color: Color) {
    val reduced = rememberReducedMotion()
    val scale = if (reduced) null else rememberInfiniteTransition(label = "halo").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo_scale"
    )
    Box(
        modifier = Modifier
            .size(HySize.pathNodeActive + 8.dp)
            .graphicsLayer {
                val s = scale?.value ?: 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.22f))
    )
}
