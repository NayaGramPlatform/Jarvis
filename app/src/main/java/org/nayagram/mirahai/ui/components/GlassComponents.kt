package org.nayagram.mirahai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.ThemeMode
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Luminous ambient glassmorphism backdrop shared across Mirah AI screens.
 */
@Composable
fun MirahGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.background, palette.backgroundMid, palette.backgroundTint)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val glowAlpha = if (palette.isDark) 0.16f else 0.22f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.cyan.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.12f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * 0.88f, h * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.lavender.copy(alpha = if (palette.isDark) 0.12f else 0.14f), Color.Transparent),
                    center = Offset(w * 0.08f, h * 0.44f),
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.08f, h * 0.44f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.emerald.copy(alpha = if (palette.isDark) 0.10f else 0.13f), Color.Transparent),
                    center = Offset(w * 0.75f, h * 0.88f),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(w * 0.75f, h * 0.88f)
            )
        }
        content()
    }
}

/** Frosted translucent glass card with crisp specular rim and gentle elevation. */
@Composable
fun MirahGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(JarvisRadii.lg),
    accentBorder: Color? = null,
    elevation: Dp = 8.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (onClick != null && pressed) 0.985f else 1f, tween(110), label = "glassCardScale")
    val borderColor = accentBorder ?: palette.glassBorder
    val outerShadow = if (palette.isDark) Color.Black.copy(alpha = 0.28f) else palette.accent.copy(alpha = 0.10f)

    val clickMod = if (onClick != null) {
        Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button) { onClick() }
    } else Modifier

    Column(
        modifier = modifier
            .scale(scale)
            .shadow(elevation = elevation, shape = shape, ambientColor = outerShadow, spotColor = outerShadow)
            .clip(shape)
            .background(palette.glassSurface)
            .border(1.2.dp, borderColor, shape)
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

/** Large comfortable primary gradient button (Royal Blue -> Neon Cyan). */
@Composable
fun MirahPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentStart: Color = LocalJarvisPalette.current.accent,
    accentEnd: Color = LocalJarvisPalette.current.cyan,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f, tween(110), label = "primaryBtnScale")
    val shape = RoundedCornerShape(JarvisRadii.md)

    Box(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 52.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = shape,
                ambientColor = accentStart.copy(alpha = 0.28f),
                spotColor = accentStart.copy(alpha = 0.28f)
            )
            .clip(shape)
            .background(
                if (enabled) Brush.horizontalGradient(listOf(accentStart, accentEnd))
                else Brush.horizontalGradient(listOf(Color(0xFF94A3B8), Color(0xFF94A3B8)))
            )
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button) { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Clean frosted glass secondary button. */
@Composable
fun MirahSecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalJarvisPalette.current.primary,
    borderColor: Color = LocalJarvisPalette.current.divider,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(110), label = "secondaryBtnScale")
    val shape = RoundedCornerShape(JarvisRadii.md)

    Box(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (palette.isDark) palette.surfaceElevated.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.88f))
            .border(1.1.dp, borderColor, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Comfortable 46dp frosted glass circle icon button. */
@Composable
fun MirahIconCircleButton(
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    tint: Color = LocalJarvisPalette.current.primary,
    accentBorder: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(110), label = "iconBtnScale")

    Box(
        modifier = modifier
            .scale(scale)
            .size(size)
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                ambientColor = palette.accent.copy(alpha = if (palette.isDark) 0.25f else 0.12f),
                spotColor = palette.accent.copy(alpha = if (palette.isDark) 0.25f else 0.12f)
            )
            .clip(CircleShape)
            .background(palette.glassSurface)
            .border(1.2.dp, accentBorder ?: palette.glassBorder, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = tint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Smooth rounded luxury toggle switch. */
@Composable
fun MirahSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.accent else if (palette.isDark) Color(0xFF233B63) else Color(0xFFCBD5E1),
        animationSpec = tween(180),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = tween(180),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .width(50.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, if (checked) palette.cyan.copy(alpha = 0.6f) else palette.divider, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun MirahSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = JarvisTypography.sectionTitle, color = palette.primary)
        if (!subtitle.isNullOrBlank()) {
            Text(text = subtitle, style = JarvisTypography.bodyMuted, color = palette.secondary)
        }
    }
}

/** Spacious navigation card with soft tinted icon badge. */
@Composable
fun MirahNavTile(
    title: String,
    subtitle: String,
    badgeText: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    MirahGlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = 14.dp,
        elevation = 5.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = badgeText, color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    color = palette.secondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("›", color = palette.muted, fontSize = 24.sp, fontWeight = FontWeight.Light)
        }
    }
}

/** Clean 3-way Light / Dark / System theme selector. */
@Composable
fun MirahThemeModeSelector(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (palette.isDark) Color(0xFF0A1D3A) else Color(0xFFE6EFFB))
            .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ThemeMode.entries.forEach { mode ->
            val active = mode == selectedMode
            val bg = when {
                active && !palette.isDark -> Color.White
                active && palette.isDark -> palette.accent
                else -> Color.Transparent
            }
            val fg = when {
                active && palette.isDark -> Color.White
                active -> palette.accent
                else -> palette.secondary
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(if (active) Modifier.shadow(4.dp, RoundedCornerShape(12.dp)) else Modifier)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable(role = Role.RadioButton) { onSelectMode(mode) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                val icon = when (mode) {
                    ThemeMode.LIGHT -> "☀"
                    ThemeMode.DARK -> "☾"
                    ThemeMode.SYSTEM -> "◐"
                }
                Text(
                    text = "$icon ${mode.label}",
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
