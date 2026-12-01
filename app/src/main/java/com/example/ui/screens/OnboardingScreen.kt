package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.HabitTracker
import com.example.model.CefrLevel
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.theme.HySize
import com.example.ui.theme.HySpacing

private const val STEP_COUNT = 3

/**
 * First-run flow: pick a starting level, a daily XP goal, and get context before the
 * microphone permission is requested (pre-permission primer improves grant rates and trust).
 */
@Composable
fun OnboardingScreen(
    onFinish: (level: CefrLevel, dailyGoalXp: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var level by rememberSaveable { mutableStateOf(CefrLevel.A1) }
    var goal by rememberSaveable { mutableIntStateOf(HabitTracker.DEFAULT_DAILY_GOAL_XP) }
    val reduced = rememberReducedMotion()

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Granted or not, the app works (typing is always available); finish either way.
        onFinish(level, goal)
    }

    BackHandler(enabled = step > 0) { step-- }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = HySpacing.xl, vertical = HySpacing.lg),
            verticalArrangement = Arrangement.spacedBy(HySpacing.lg)
        ) {
            StepDots(current = step)

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (reduced) fadeIn() togetherWith fadeOut()
                    else {
                        val forward = targetState > initialState
                        (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                    }
                },
                label = "onboarding_step",
                modifier = Modifier.weight(1f)
            ) { current ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(HySpacing.md)
                ) {
                    when (current) {
                        0 -> LevelStep(selected = level, onSelect = { level = it })
                        1 -> GoalStep(selected = goal, onSelect = { goal = it })
                        else -> MicPrimerStep()
                    }
                }
            }

            if (step < STEP_COUNT - 1) {
                Button(
                    onClick = { step++ },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_next")
                ) { Text("Continuar") }
            } else {
                Button(
                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_allow_mic")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null)
                    Spacer(Modifier.size(HySpacing.sm))
                    Text("Permitir micrófono y empezar")
                }
                TextButton(
                    onClick = { onFinish(level, goal) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_skip_mic")
                ) { Text("Ahora no, prefiero escribir") }
            }
        }
    }
}

@Composable
private fun StepDots(current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(HySpacing.sm),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Paso ${current + 1} de $STEP_COUNT"
        }
    ) {
        repeat(STEP_COUNT) { i ->
            Surface(
                shape = RoundedCornerShape(50),
                color = if (i <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(width = if (i == current) 36.dp else 14.dp, height = 6.dp)
            ) {}
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() }
    )
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(HySpacing.xs))
}

@Composable
private fun LevelStep(selected: CefrLevel, onSelect: (CefrLevel) -> Unit) {
    StepTitle(
        title = "¡Bienvenido a HablaYa!",
        subtitle = "Practica conversaciones reales en Nueva York. ¿Desde qué nivel quieres empezar?"
    )
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
        CefrLevel.entries.forEach { lvl ->
            ChoiceCard(
                selected = lvl == selected,
                title = lvl.fullBadge,
                description = lvl.descriptionEs,
                onClick = { onSelect(lvl) },
                testTag = "onboarding_level_${lvl.code.lowercase()}"
            )
        }
    }
    Text(
        text = "Puedes cambiar de nivel cuando quieras desde el mapa.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun GoalStep(selected: Int, onSelect: (Int) -> Unit) {
    StepTitle(
        title = "Tu meta diaria",
        subtitle = "Pocos minutos cada día valen más que una sesión larga a la semana."
    )
    val labels = mapOf(
        30 to ("Relajada" to "≈ 5 min · 1 misión"),
        50 to ("Constante" to "≈ 10 min · 2 misiones"),
        100 to ("Intensa" to "≈ 20 min · varias misiones")
    )
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(HySpacing.sm)) {
        HabitTracker.DAILY_GOAL_OPTIONS.forEach { xp ->
            val (name, hint) = labels[xp] ?: ("$xp XP" to "")
            ChoiceCard(
                selected = xp == selected,
                title = "$name · $xp XP",
                description = hint,
                onClick = { onSelect(xp) },
                testTag = "onboarding_goal_$xp",
                icon = { Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            )
        }
    }
}

@Composable
private fun MicPrimerStep() {
    StepTitle(
        title = "Habla en voz alta",
        subtitle = "HablaYa escucha tu respuesta para darte feedback al instante, como en una conversación real."
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(HySpacing.lg), verticalArrangement = Arrangement.spacedBy(HySpacing.md)) {
            PrimerPoint(Icons.Filled.RecordVoiceOver, "Solo usamos el micrófono mientras practicas un turno.")
            PrimerPoint(Icons.Filled.CheckCircle, "Tu voz se transcribe para evaluar la frase; no guardamos grabaciones.")
            PrimerPoint(Icons.Filled.Mic, "¿Prefieres no hablar? Siempre puedes responder escribiendo.")
        }
    }
}

@Composable
private fun PrimerPoint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(HySpacing.md), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(HySize.iconSm))
            }
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun ChoiceCard(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit,
    testTag: String,
    icon: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(HySpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(HySpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon?.invoke()
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (description.isNotBlank()) {
                    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
