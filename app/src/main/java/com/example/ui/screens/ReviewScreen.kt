package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.WordDiff
import com.example.domain.WordStatus
import com.example.model.InputMode
import com.example.speech.DictationState
import com.example.ui.components.ConfettiBurst
import com.example.ui.motion.rememberHaptics
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.theme.HySpacing
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.ReviewSessionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    state: ReviewSessionState,
    dictationState: DictationState,
    isInlineSpeechSupported: Boolean,
    onClose: () -> Unit,
    onSwitchMode: (InputMode) -> Unit,
    onInputChange: (String) -> Unit,
    onStartDictation: () -> Unit,
    onStopDictation: () -> Unit,
    onPlayContext: () -> Unit,
    onPlayTarget: () -> Unit,
    onPlayChunk: (String) -> Unit,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val reduced = rememberReducedMotion()
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartDictation() else onSwitchMode(InputMode.WRITE)
    }
    val speakAvailable = isInlineSpeechSupported
    LaunchedEffect(speakAvailable) {
        if (!speakAvailable && state.inputMode == InputMode.SPEAK) onSwitchMode(InputMode.WRITE)
    }
    LaunchedEffect(state.result) {
        when (state.result?.correct) {
            true -> haptics.success()
            false -> haptics.error()
            null -> Unit
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (state.finished) {
            ReviewFinished(state = state, onClose = onClose)
            return@Box
        }
        val item = state.current ?: return@Box

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = HySpacing.gutter)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Salir del repaso") }
                LinearProgressIndicator(
                    progress = { (state.index + if (state.result != null) 1 else 0).toFloat() / state.items.size },
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp),
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                Text(
                    "${state.index + 1}/${state.items.size}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = HySpacing.md)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = HySpacing.lg),
                verticalArrangement = Arrangement.spacedBy(HySpacing.lg)
            ) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        item.source.labelEs,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = item.promptEs,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                item.contextEn?.let { line ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(HySpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("“$line”", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = onPlayContext) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar la frase")
                            }
                        }
                    }
                }

                if (speakAvailable) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = state.inputMode == InputMode.SPEAK,
                            onClick = { onSwitchMode(InputMode.SPEAK) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            icon = { Icon(Icons.Filled.Mic, null, modifier = Modifier.size(18.dp)) }
                        ) { Text("Hablar") }
                        SegmentedButton(
                            selected = state.inputMode == InputMode.WRITE,
                            onClick = { onSwitchMode(InputMode.WRITE) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            icon = { Icon(Icons.Filled.Keyboard, null, modifier = Modifier.size(18.dp)) }
                        ) { Text("Escribir") }
                    }
                }

                if (state.inputMode == InputMode.SPEAK && speakAvailable) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = {
                                when {
                                    state.result != null -> Unit
                                    dictationState.isListening -> onStopDictation()
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED -> onStartDictation()
                                    else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            color = if (dictationState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(84.dp)
                                .semantics { contentDescription = if (dictationState.isListening) "Detener" else "Hablar" }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (dictationState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(HySpacing.sm))
                        Text(
                            text = when {
                                dictationState.isListening -> "Te escucho…"
                                state.input.isNotBlank() -> "“${state.input}”"
                                else -> "Toca y responde en voz alta"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = state.input,
                        onValueChange = onInputChange,
                        enabled = state.result == null,
                        label = { Text("Escribe en inglés") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_input")
                    )
                }

                val result = state.result
                AnimatedVisibility(
                    visible = result != null,
                    enter = if (reduced) fadeIn() else fadeIn() + slideInVertically { it / 3 } + scaleIn(initialScale = 0.94f)
                ) {
                    if (result != null) {
                        ReviewResultCard(
                            correct = result.correct,
                            saidEn = result.saidEn,
                            targetEn = result.targetEn,
                            onPlayTarget = onPlayTarget,
                            onPlayChunk = onPlayChunk
                        )
                    }
                }
            }

            Button(
                onClick = if (state.result == null) onCheck else onNext,
                enabled = state.result != null || state.input.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(bottom = 4.dp)
                    .testTag("review_primary_button")
            ) {
                Text(
                    when {
                        state.result == null -> "Comprobar"
                        state.isLast -> "Terminar repaso"
                        else -> "Siguiente"
                    }
                )
            }
            Spacer(Modifier.height(HySpacing.sm))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewResultCard(
    correct: Boolean,
    saidEn: String,
    targetEn: String,
    onPlayTarget: () -> Unit,
    onPlayChunk: (String) -> Unit
) {
    val semantic = LocalSemanticColors.current
    val accent = if (correct) semantic.success else semantic.warning
    val tokens = remember(saidEn, targetEn) { WordDiff.align(saidEn, targetEn) }
    val chunks = remember(saidEn, targetEn) { WordDiff.missingChunks(saidEn, targetEn) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (correct) semantic.successContainer else semantic.warningContainer,
        border = BorderStroke(1.5.dp, accent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(HySpacing.lg), verticalArrangement = Arrangement.spacedBy(HySpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
                Icon(if (correct) Icons.Filled.CheckCircle else Icons.Filled.Lightbulb, contentDescription = null, tint = accent)
                Text(
                    if (correct) "¡Bien dicho!" else "Casi · compara con la frase modelo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tokens.forEach { token ->
                    val color = when (token.status) {
                        WordStatus.MATCH -> semantic.success
                        WordStatus.MISSING -> MaterialTheme.colorScheme.tertiary
                        WordStatus.EXTRA -> MaterialTheme.colorScheme.error
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (token.status == WordStatus.MATCH) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        border = if (token.status == WordStatus.MISSING) BorderStroke(1.dp, color) else null
                    ) {
                        Text(
                            text = if (token.status == WordStatus.MISSING) "＿ ${token.text}" else token.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = color,
                            textDecoration = if (token.status == WordStatus.EXTRA) TextDecoration.LineThrough else null,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("“$targetEn”", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onPlayTarget) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar la frase modelo")
                }
            }
            if (!correct && chunks.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chunks.forEach { chunk ->
                        Surface(
                            onClick = { onPlayChunk(chunk) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                "🔊 Repetir: «$chunk»",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewFinished(state: ReviewSessionState, onClose: () -> Unit) {
    val semantic = LocalSemanticColors.current
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(HySpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(HySpacing.lg, Alignment.CenterVertically)
        ) {
            Surface(shape = CircleShape, color = semantic.successContainer, modifier = Modifier.size(96.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = semantic.success, modifier = Modifier.size(52.dp))
                }
            }
            Text(
                if (state.onlyMistakes) "¡Errores practicados!" else "¡Repaso de hoy completado!",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Text(
                "${state.correctCount} de ${state.items.size} correctas" + if (state.xpEarned > 0) " · +${state.xpEarned} XP" else "",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (state.onlyMistakes) {
                Text(
                    "Cada error sale del cuaderno cuando lo aciertas dos veces seguidas.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Volver al mapa") }
        }
        if (state.correctCount > 0) {
            ConfettiBurst(
                colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, semantic.success),
                pieceCount = 60
            )
        }
    }
}
