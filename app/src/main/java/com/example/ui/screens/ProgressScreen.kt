package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.theme.HySpacing
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.CanDoItem
import com.example.ui.viewmodel.ProgressUiState

private const val DAY_LETTERS = "LMXJVSD"

/** Day-of-week letter (Monday-first) for an epoch day; 1970-01-01 was a Thursday. */
private fun dayLetter(epochDay: Long): Char = DAY_LETTERS[(((epochDay + 3) % 7 + 7) % 7).toInt()]

@Composable
fun ProgressScreen(state: ProgressUiState, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = HySpacing.gutter, vertical = HySpacing.md),
        verticalArrangement = Arrangement.spacedBy(HySpacing.lg)
    ) {
        item {
            Text("Tu progreso", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(
                "Lo que has logrado, en hechos concretos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item { WeeklyCard(state) }
        item {
            Text(
                "Ya puedes… (${state.achieved.size} de ${state.totalLessons})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
        if (state.achieved.isEmpty()) {
            item {
                Text(
                    "Completa tu primera misión y aquí aparecerá lo que ya sabes hacer en inglés.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.achieved, key = { it.lessonId }) { CanDoRow(it) }
        if (state.upcoming.isNotEmpty()) {
            item {
                Text(
                    "Próximo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            items(state.upcoming, key = { "next_${it.lessonId}" }) { CanDoRow(it) }
        }
    }
}

@Composable
private fun WeeklyCard(state: ProgressUiState) {
    val w = state.weekly
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(HySpacing.lg), verticalArrangement = Arrangement.spacedBy(HySpacing.md)) {
            Text("Esta semana", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = if (w.phrasesSaid == 0 && w.xp == 0) {
                    "Aún no has practicado esta semana. Una misión corta basta para empezar."
                } else {
                    "Dijiste ${w.phrasesSaid} ${if (w.phrasesSaid == 1) "frase" else "frases"}" +
                        (if (w.spokenPhrases > 0) " (${w.spokenPhrases} en voz alta)" else "") +
                        " · ${w.speakingMinutes} min hablando"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(HySpacing.sm), modifier = Modifier.fillMaxWidth()) {
                Stat("${w.activeDays}/7", "días activos", Modifier.weight(1f))
                Stat("${w.speakingMinutes}", "min hablando", Modifier.weight(1f))
                Stat("+${w.xp}", "XP", Modifier.weight(1f))
            }
            XpBars(xpByDay = w.xpByDay, todayEpochDay = state.todayEpochDay)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(
            modifier = Modifier
                .padding(vertical = HySpacing.md)
                .clearAndSetSemantics { contentDescription = "$value $label" },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Seven animated bars (oldest -> today) of daily XP. */
@Composable
private fun XpBars(xpByDay: List<Int>, todayEpochDay: Long) {
    val reduced = rememberReducedMotion()
    val grow = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(xpByDay) { if (!reduced) grow.animateTo(1f, tween(700)) }
    val max = (xpByDay.maxOrNull() ?: 0).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val todayColor = LocalSemanticColors.current.success
    val track = MaterialTheme.colorScheme.surface
    Column(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "XP por día, últimos 7 días: " + xpByDay.joinToString(", ")
        }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            val slot = size.width / xpByDay.size
            val barWidth = slot * 0.5f
            xpByDay.forEachIndexed { i, xp ->
                val x = slot * i + (slot - barWidth) / 2
                drawRoundRect(track, Offset(x, 0f), Size(barWidth, size.height), CornerRadius(8f, 8f))
                val h = size.height * (xp.toFloat() / max) * grow.value
                if (h > 0f) {
                    drawRoundRect(
                        color = if (i == xpByDay.lastIndex) todayColor else barColor,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            xpByDay.indices.forEach { i ->
                Text(
                    dayLetter(todayEpochDay - (xpByDay.lastIndex - i)).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CanDoRow(item: CanDoItem) {
    val semantic = LocalSemanticColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (item.achieved) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(HySpacing.md)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HySpacing.md)
        ) {
            Surface(
                shape = CircleShape,
                color = if (item.achieved) semantic.successContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (item.achieved) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                        contentDescription = if (item.achieved) "Logrado" else "Pendiente",
                        tint = if (item.achieved) semantic.success else MaterialTheme.colorScheme.outline
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(item.skillEs, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "${item.levelBadge} · ${item.stopLabelEs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
