package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.theme.HablaYaTheme
import com.example.ui.theme.HyMotion
import com.example.ui.theme.HySize
import com.example.ui.theme.HySpacing

/**
 * Compact pill used in HUDs (streak, XP, goals). [spokenLabel] replaces the visual text for
 * screen readers when the visual form is abbreviated.
 */
@Composable
fun HyStatPill(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color,
    spokenLabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        modifier = modifier.clearAndSetSemantics { contentDescription = spokenLabel }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HySpacing.sm + 1.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HySpacing.xs)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(HySize.iconSm))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Animated circular progress (daily goal ring). Content is drawn centered inside. */
@Composable
fun HyProgressRing(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeWidth: Dp = 4.dp,
    content: @Composable () -> Unit = {}
) {
    val reduced = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (reduced) tween(0) else tween(HyMotion.LONG_MS * 2),
        label = "ring_progress"
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            val inset = strokeWidth.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = stroke)
            if (animated > 0f) {
                drawArc(color, -90f, 360f * animated, false, topLeft, arcSize, style = stroke)
            }
        }
        content()
    }
}

@Preview(name = "Pills · claro")
@Preview(name = "Pills · fuente 1.5x", fontScale = 1.5f)
@Composable
private fun HyStatPillPreview() {
    HablaYaTheme(themeMode = ThemeMode.LIGHT) {
        Row(horizontalArrangement = Arrangement.spacedBy(HySpacing.sm), modifier = Modifier.padding(HySpacing.lg)) {
            HyStatPill(
                icon = Icons.Filled.LocalFireDepartment,
                text = "3 días",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                iconTint = MaterialTheme.colorScheme.secondary,
                spokenLabel = "Racha de 3 días"
            )
            HyProgressRing(
                fraction = 0.6f,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )
        }
    }
}

@Preview(name = "Ring · oscuro")
@Composable
private fun HyProgressRingDarkPreview() {
    HablaYaTheme(themeMode = ThemeMode.DARK) {
        Surface {
            HyProgressRing(
                fraction = 0.35f,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
                size = 56.dp,
                modifier = Modifier.padding(HySpacing.lg)
            )
        }
    }
}
