package org.nayagram.mirahai.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tactile 3D button styling inspired by vibrant rounded physical buttons:
 * bright top specular highlight, smooth vertical gradient, thick beveled
 * bottom ledge, luminous rim border, and soft outer drop shadow.
 */
data class Jarvis3DStyle(
    val topColor: Color,
    val bottomColor: Color,
    val ledgeColor: Color,
    val borderColor: Color,
    val glowColor: Color = borderColor,
    val textColor: Color = Color.White,
    val subtitleColor: Color = Color.White.copy(alpha = 0.88f)
)

/** Seven semantic robotic 3D button variants plus backwards-compatible aliases. */
object Jarvis3DStyles {
    /** 1. Primary 3D Action — bright Neon Cyan to Royal Blue. */
    val Primary3D = Jarvis3DStyle(
        topColor = Color(0xFF38BDF8),
        bottomColor = Color(0xFF2563EB),
        ledgeColor = Color(0xFF1E3A8A),
        borderColor = Color(0xFFBAE6FD),
        glowColor = Color(0xFF22D3EE)
    )

    /** 2. Secondary Action — luminous Deep Navy translucent panel. */
    val Secondary3D = Jarvis3DStyle(
        topColor = Color(0xFF1A4278),
        bottomColor = Color(0xFF0E2950),
        ledgeColor = Color(0xFF06162E),
        borderColor = Color(0xFF60A5FA).copy(alpha = 0.72f),
        glowColor = Color(0xFF38BDF8),
        textColor = Color(0xFFF8FAFC),
        subtitleColor = Color(0xFFBAE6FD)
    )

    /** 3. Voice Control — bright Emerald Green to Teal. */
    val Voice3D = Jarvis3DStyle(
        topColor = Color(0xFF34D399),
        bottomColor = Color(0xFF059669),
        ledgeColor = Color(0xFF065F46),
        borderColor = Color(0xFFA7F3D0),
        glowColor = Color(0xFF10B981)
    )

    /** 4. Navigation — sky blue to electric royal blue. */
    val Navigation3D = Jarvis3DStyle(
        topColor = Color(0xFF60A5FA),
        bottomColor = Color(0xFF1D4ED8),
        ledgeColor = Color(0xFF172554),
        borderColor = Color(0xFFDBEAFE),
        glowColor = Color(0xFF3B82F6)
    )

    /** 5. Security — electric indigo/violet. */
    val Security3D = Jarvis3DStyle(
        topColor = Color(0xFFA78BFA),
        bottomColor = Color(0xFF6D28D9),
        ledgeColor = Color(0xFF3B0764),
        borderColor = Color(0xFFDDD6FE),
        glowColor = Color(0xFF8B5CF6)
    )

    /** 6. Settings — bright warm amber/gold accent. */
    val Settings3D = Jarvis3DStyle(
        topColor = Color(0xFFFBBF24),
        bottomColor = Color(0xFFD97706),
        ledgeColor = Color(0xFF78350F),
        borderColor = Color(0xFFFEF3C7),
        glowColor = Color(0xFFF59E0B),
        textColor = Color(0xFF0F172A),
        subtitleColor = Color(0xFF1E293B)
    )

    /** 7. Destructive Action — vivid coral red to crimson. */
    val Destructive3D = Jarvis3DStyle(
        topColor = Color(0xFFFB7185),
        bottomColor = Color(0xFFE11D48),
        ledgeColor = Color(0xFF881337),
        borderColor = Color(0xFFFFE4E6),
        glowColor = Color(0xFFEF4444)
    )

    // Backwards-compatible aliases used across existing screens
    val CyanPrimary: Jarvis3DStyle = Primary3D
    val NavyGlass: Jarvis3DStyle = Secondary3D
    val EmeraldActive: Jarvis3DStyle = Voice3D
    val NeuralPurple: Jarvis3DStyle = Security3D
    val AmberAccent: Jarvis3DStyle = Settings3D
    val CrimsonStop: Jarvis3DStyle = Destructive3D
}

/**
 * Tactile 3D beveled button with minimum 48dp touch target, layered shadow,
 * glossy top highlight, optional leading icon, and spring press physics.
 */
@Composable
fun Jarvis3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    style: Jarvis3DStyle = Jarvis3DStyles.Secondary3D,
    enabled: Boolean = true,
    cornerRadius: Dp = 18.dp,
    depth: Dp = 4.dp,
    fontSize: TextUnit = 13.sp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    leadingIcon: (@Composable () -> Unit)? = null,
    accessibilityLabel: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressOffset by animateDpAsState(
        targetValue = if (pressed && enabled) depth - 1.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessHigh),
        label = "jarvis3dPressOffset"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
        label = "jarvis3dPressScale"
    )

    val shape = RoundedCornerShape(cornerRadius)
    val effectiveTop = if (enabled) style.topColor else Color(0xFF284366)
    val effectiveBottom = if (enabled) style.bottomColor else Color(0xFF162C47)
    val effectiveLedge = if (enabled) style.ledgeColor else Color(0xFF0A192D)
    val effectiveBorder = if (enabled) style.borderColor else Color(0xFF476485)
    val effectiveText = if (enabled) style.textColor else Color(0xFF94A3B8)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .padding(bottom = depth)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                if (!accessibilityLabel.isNullOrBlank()) contentDescription = accessibilityLabel
            },
        contentAlignment = Alignment.Center
    ) {
        // Soft ambient drop shadow & extruded 3D bottom ledge
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .shadow(
                    elevation = if (enabled && !pressed) 6.dp else 2.dp,
                    shape = shape,
                    ambientColor = style.glowColor.copy(alpha = 0.45f),
                    spotColor = style.glowColor.copy(alpha = 0.55f)
                )
                .clip(shape)
                .background(effectiveLedge)
        )

        // Tactile glossy cap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .offset(y = pressOffset)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(effectiveTop, effectiveBottom)))
                .border(1.3.dp, effectiveBorder, shape),
            contentAlignment = Alignment.Center
        ) {
            // Upper specular glass sheen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .height(5.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (enabled) 0.42f else 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
                Column(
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
                            color = if (enabled) style.subtitleColor else Color(0xFF64748B),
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
}

/** Compact tactile 3D pill button maintaining a 48dp minimum touch target. */
@Composable
fun Jarvis3DPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Jarvis3DStyle = Jarvis3DStyles.Secondary3D,
    enabled: Boolean = true,
    fontSize: TextUnit = 12.sp,
    leadingIcon: (@Composable () -> Unit)? = null,
    accessibilityLabel: String? = null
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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
        leadingIcon = leadingIcon,
        accessibilityLabel = accessibilityLabel
    )
}
