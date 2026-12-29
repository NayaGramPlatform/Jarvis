package org.nayagram.mirahai.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Preset 3D glossy tactile color styles tuned for Mirah AI's dark Jarvis HUD. */
data class Jarvis3DStyle(
    val topColor: Color,
    val bottomColor: Color,
    val ledgeColor: Color,
    val borderColor: Color,
    val textColor: Color = Color.White,
    val subtitleColor: Color = Color(0xFFE0F2FE)
)

object Jarvis3DStyles {
    val CyanPrimary = Jarvis3DStyle(
        topColor = Color(0xFF0EA5E9),
        bottomColor = Color(0xFF1D4ED8),
        ledgeColor = Color(0xFF0B2A6B),
        borderColor = Color(0xFF7DD3FC)
    )
    val NeuralPurple = Jarvis3DStyle(
        topColor = Color(0xFF6366F1),
        bottomColor = Color(0xFF7E22CE),
        ledgeColor = Color(0xFF3B0764),
        borderColor = Color(0xFFC4B5FD)
    )
    val EmeraldActive = Jarvis3DStyle(
        topColor = Color(0xFF10B981),
        bottomColor = Color(0xFF047857),
        ledgeColor = Color(0xFF064E3B),
        borderColor = Color(0xFF6EE7B7)
    )
    val AmberAccent = Jarvis3DStyle(
        topColor = Color(0xFFF59E0B),
        bottomColor = Color(0xFFD97706),
        ledgeColor = Color(0xFF78350F),
        borderColor = Color(0xFFFDE68A),
        textColor = Color(0xFF091426),
        subtitleColor = Color(0xFF1E293B)
    )
    val NavyGlass = Jarvis3DStyle(
        topColor = Color(0xFF12325C),
        bottomColor = Color(0xFF081B36),
        ledgeColor = Color(0xFF030B17),
        borderColor = Color(0xFF38BDF8).copy(alpha = 0.58f),
        textColor = Color(0xFFEFF6FF),
        subtitleColor = Color(0xFF7DD3FC)
    )
    val CrimsonStop = Jarvis3DStyle(
        topColor = Color(0xFFEF4444),
        bottomColor = Color(0xFFB91C1C),
        ledgeColor = Color(0xFF450A0A),
        borderColor = Color(0xFFFCA5A5)
    )
}

/**
 * Tactile 3D beveled button with extruded bottom ledge, inner top glossy sheen,
 * and smooth physical press-down travel.
 */
@Composable
fun Jarvis3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    style: Jarvis3DStyle = Jarvis3DStyles.NavyGlass,
    enabled: Boolean = true,
    cornerRadius: Dp = 16.dp,
    depth: Dp = 4.dp,
    fontSize: TextUnit = 14.sp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    accessibilityLabel: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        targetValue = if (pressed && enabled) depth else 0.dp,
        animationSpec = tween(75),
        label = "jarvis_3d_press"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val effectiveTop = if (enabled) style.topColor else Color(0xFF1E293B)
    val effectiveBottom = if (enabled) style.bottomColor else Color(0xFF0F172A)
    val effectiveLedge = if (enabled) style.ledgeColor else Color(0xFF020617)
    val effectiveBorder = if (enabled) style.borderColor else Color(0xFF334155)
    val effectiveText = if (enabled) style.textColor else Color(0xFF64748B)

    Box(
        modifier = modifier
            .padding(bottom = depth)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .semantics {
                if (!accessibilityLabel.isNullOrBlank()) contentDescription = accessibilityLabel
            }
    ) {
        // Extruded 3D bottom ledge
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .clip(shape)
                .background(effectiveLedge)
        )
        // Top tactile glossy cap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = pressOffset)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(effectiveTop, effectiveBottom)))
                .border(1.2.dp, effectiveBorder, shape)
        ) {
            // Subtle upper specular highlight line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .align(Alignment.TopCenter)
                    .background(Color.White.copy(alpha = if (enabled) 0.22f else 0.05f), RoundedCornerShape(999.dp))
                    .padding(top = 2.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = text,
                    color = effectiveText,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = if (enabled) style.subtitleColor else Color(0xFF475569),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Compact tactile 3D horizontal pill button ideal for toolbars and secondary actions. */
@Composable
fun Jarvis3DPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Jarvis3DStyle = Jarvis3DStyles.NavyGlass,
    enabled: Boolean = true,
    fontSize: TextUnit = 12.sp
) {
    Jarvis3DButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        style = style,
        enabled = enabled,
        cornerRadius = 999.dp,
        depth = 3.dp,
        fontSize = fontSize,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    )
}
