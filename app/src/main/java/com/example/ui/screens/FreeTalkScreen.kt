package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.InputMode
import com.example.speech.DictationState
import com.example.ui.theme.HySpacing
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.FreeTalkBubble
import com.example.ui.viewmodel.FreeTalkState
import com.example.ui.viewmodel.FreeTalkViewModel

@Composable
fun FreeTalkScreen(
    state: FreeTalkState,
    dictationState: DictationState,
    isInlineSpeechSupported: Boolean,
    onClose: () -> Unit,
    onInputChange: (String) -> Unit,
    onSwitchMode: (InputMode) -> Unit,
    onStartDictation: () -> Unit,
    onStopDictation: () -> Unit,
    onSend: () -> Unit,
    onRetry: () -> Unit,
    onPlayLine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartDictation() else onSwitchMode(InputMode.WRITE)
    }
    LaunchedEffect(state.bubbles.size, state.isWaiting) {
        val count = state.bubbles.size + if (state.isWaiting) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .widthIn(max = 680.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = HySpacing.sm)) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Salir de la conversación") }
            Column(modifier = Modifier.weight(1f)) {
                Text("Conversación libre · beta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${state.partnerRoleEs} · ${state.learnerTurns.coerceAtMost(FreeTalkViewModel.MAX_LEARNER_TURNS)}/${FreeTalkViewModel.MAX_LEARNER_TURNS} respuestas · no afecta tus estrellas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(HySpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(HySpacing.md)
        ) {
            itemsIndexed(state.bubbles) { _, bubble -> Bubble(bubble, onPlayLine) }
            if (state.isWaiting) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("${state.partnerRoleEs} está escribiendo…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        state.errorEs?.let { error ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Row(modifier = Modifier.padding(HySpacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRetry) { Text("Reintentar") }
                }
            }
        }

        if (state.finished) {
            Surface(color = LocalSemanticColors.current.successContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(HySpacing.lg), verticalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
                    Text("¡Gran conversación! +${state.xpEarned} XP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Terminar") }
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(HySpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HySpacing.sm)
            ) {
                if (isInlineSpeechSupported) {
                    IconButton(onClick = {
                        onSwitchMode(if (state.inputMode == InputMode.SPEAK) InputMode.WRITE else InputMode.SPEAK)
                    }) {
                        Icon(
                            if (state.inputMode == InputMode.SPEAK) Icons.Filled.Keyboard else Icons.Filled.Mic,
                            contentDescription = if (state.inputMode == InputMode.SPEAK) "Cambiar a escribir" else "Cambiar a hablar"
                        )
                    }
                }
                if (state.inputMode == InputMode.SPEAK && isInlineSpeechSupported) {
                    Surface(
                        onClick = {
                            when {
                                dictationState.isListening -> onStopDictation()
                                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> onStartDictation()
                                else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        color = if (dictationState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (dictationState.isListening) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null)
                            Text(
                                text = when {
                                    dictationState.isListening -> "  Te escucho…"
                                    state.input.isNotBlank() -> "  “${state.input}”"
                                    else -> "  Toca para hablar"
                                },
                                maxLines = 2
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = state.input,
                        onValueChange = onInputChange,
                        placeholder = { Text("Responde en inglés…") },
                        modifier = Modifier.weight(1f),
                        enabled = !state.isWaiting
                    )
                }
                FilledIconButton(onClick = onSend, enabled = state.input.isNotBlank() && !state.isWaiting) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar")
                }
            }
        }
    }
}

@Composable
private fun Bubble(bubble: FreeTalkBubble, onPlayLine: (String) -> Unit) {
    val semantic = LocalSemanticColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (bubble.fromLearner) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(HySpacing.xs)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp, topEnd = 18.dp,
                bottomStart = if (bubble.fromLearner) 18.dp else 4.dp,
                bottomEnd = if (bubble.fromLearner) 4.dp else 18.dp
            ),
            color = if (bubble.fromLearner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Row(modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    bubble.textEn,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (bubble.fromLearner) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!bubble.fromLearner) {
                    IconButton(onClick = { onPlayLine(bubble.textEn) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        AnimatedVisibility(visible = bubble.tipEs.isNotBlank() || bubble.betterPhrasingEn != null, enter = fadeIn() + slideInVertically()) {
            Surface(shape = RoundedCornerShape(12.dp), color = semantic.warningContainer, modifier = Modifier.widthIn(max = 300.dp)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    if (bubble.tipEs.isNotBlank()) Text("💡 ${bubble.tipEs}", style = MaterialTheme.typography.bodySmall)
                    bubble.betterPhrasingEn?.let { Text("Más natural: “$it”", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}
