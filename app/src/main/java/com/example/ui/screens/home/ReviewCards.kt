package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.MistakeEntry
import com.example.domain.ReviewItem
import com.example.domain.ReviewSource
import com.example.ui.theme.HySpacing
import com.example.ui.theme.LocalSemanticColors

/** Daily 3-minute review entry point shown at the top of Home. */
@Composable
fun DailyReviewCard(
    items: List<ReviewItem>,
    mistakesCount: Int,
    onStartReview: () -> Unit,
    onOpenNotebook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val hasItems = items.isNotEmpty()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (hasItems) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(HySpacing.lg), verticalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HySpacing.md)) {
                Surface(
                    shape = CircleShape,
                    color = if (hasItems) MaterialTheme.colorScheme.primary else semantic.success,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (hasItems) Icons.Filled.Replay else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasItems) "Repaso de hoy · ${items.size} ${if (items.size == 1) "frase" else "frases"} · ~${(items.size + 1) / 2} min" else "Repaso de hoy al día",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (hasItems) summarize(items) else "Completa misiones para desbloquear frases que repasar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasItems) {
                    Button(onClick = onStartReview, modifier = Modifier.testTag("start_daily_review")) { Text("Empezar") }
                }
                if (mistakesCount > 0) {
                    TextButton(onClick = onOpenNotebook, modifier = Modifier.testTag("open_mistakes_notebook")) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Cuaderno de errores ($mistakesCount)")
                    }
                }
            }
        }
    }
}

private fun summarize(items: List<ReviewItem>): String {
    val counts = items.groupingBy { it.source }.eachCount()
    return listOfNotNull(
        counts[ReviewSource.MISTAKE]?.let { "$it ${if (it == 1) "error" else "errores"}" },
        counts[ReviewSource.DUE_LESSON]?.let { "$it de lecciones" },
        counts[ReviewSource.POCKET_CARD]?.let { "$it ${if (it == 1) "frase" else "frases"} de bolsillo" }
    ).joinToString(" · ")
}

/** Saved mistakes with the corrected phrase, audio and a practice button. */
@Composable
fun MistakesNotebookContent(
    mistakes: List<MistakeEntry>,
    onPractice: () -> Unit,
    onPlay: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    Column(modifier = modifier.padding(horizontal = HySpacing.xl), verticalArrangement = Arrangement.spacedBy(HySpacing.md)) {
        Text(
            "Cuaderno de errores",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            "Cada frase sale del cuaderno cuando la aciertas dos veces seguidas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onPractice,
            enabled = mistakes.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("practice_mistakes")
        ) { Text("Practicar mis errores (${mistakes.size})") }

        LazyColumn(
            modifier = Modifier.heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(HySpacing.sm)
        ) {
            items(mistakes, key = { it.turnId }) { m ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(modifier = Modifier.padding(HySpacing.md), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(m.taskEs, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "“${m.userAnswerEn}”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textDecoration = TextDecoration.LineThrough
                            )
                            Text(
                                "“${m.correctEn}”",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.success
                            )
                            if (m.timesCorrect > 0) {
                                Text("1 de 2 aciertos para dominarla", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { onPlay(m.correctEn) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar la frase correcta")
                        }
                        IconButton(onClick = { onDelete(m.turnId) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Quitar del cuaderno", tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
}
