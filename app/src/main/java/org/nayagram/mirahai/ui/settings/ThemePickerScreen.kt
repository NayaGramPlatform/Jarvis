package org.nayagram.mirahai.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.data.ThemeMode
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.MirahThemeModeSelector
import org.nayagram.mirahai.ui.home.accentColor
import org.nayagram.mirahai.ui.home.drawableResOrNull
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Luxury glassmorphism Theme Gallery for switching between the 4 illustrated
 * Mirah AI scenes, Minimal Glass HUD, and Light / Dark / System mode.
 */
@Composable
fun ThemePickerScreen(
    selectedTheme: MirahSceneTheme,
    isDarkTheme: Boolean,
    onSelectTheme: (MirahSceneTheme) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onBack: () -> Unit,
    themeMode: ThemeMode = if (isDarkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
    onSelectThemeMode: (ThemeMode) -> Unit = { mode -> onToggleDarkMode(mode == ThemeMode.DARK) }
) {
    val palette = LocalJarvisPalette.current
    val portraitThemes = remember { MirahSceneTheme.PORTRAIT_THEMES }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsTopBar(title = "Themes", backLabel = "Done", onBack = onBack)

            // Appearance Polarity Selector (Light | Dark | System)
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 16.dp,
                elevation = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MirahSectionHeader(
                        title = "App Appearance",
                        subtitle = "Bright luxury glass is default. Switch anytime."
                    )
                    MirahThemeModeSelector(
                        selectedMode = themeMode,
                        onSelectMode = onSelectThemeMode
                    )
                }
            }

            MirahSectionHeader(
                title = "Conversation Scenes",
                subtitle = "Tap any scene to apply it to your Mirah AI stage immediately."
            )

            // 2x2 Portrait Scene Gallery
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                portraitThemes.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { theme ->
                            ThemePortraitCard(
                                theme = theme,
                                selected = theme == selectedTheme,
                                onClick = { onSelectTheme(theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Theme 05: Minimal Glass HUD
            val minimalSelected = selectedTheme == MirahSceneTheme.MINIMAL_HUD
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                accentBorder = if (minimalSelected) palette.accent else null,
                contentPadding = 16.dp,
                elevation = if (minimalSelected) 10.dp else 5.dp,
                onClick = { onSelectTheme(MirahSceneTheme.MINIMAL_HUD) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(palette.cyan.copy(alpha = 0.45f), palette.accent.copy(alpha = 0.18f))))
                                .border(1.2.dp, palette.accent.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("05", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.primary)
                        }
                        Column {
                            Text(
                                text = MirahSceneTheme.MINIMAL_HUD.title,
                                color = palette.primary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = MirahSceneTheme.MINIMAL_HUD.subtitle,
                                color = palette.secondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(if (minimalSelected) palette.accent else palette.surfaceElevated)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (minimalSelected) "Active ✓" else "Select",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (minimalSelected) Color.White else palette.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ThemePortraitCard(
    theme: MirahSceneTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val accent = theme.accentColor()
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent else palette.glassBorder,
        animationSpec = tween(200),
        label = "theme_card_border"
    )
    val shape = RoundedCornerShape(JarvisRadii.lg)
    Box(
        modifier = modifier
            .aspectRatio(0.70f)
            .shadow(
                elevation = if (selected) 10.dp else 6.dp,
                shape = shape,
                ambientColor = accent.copy(alpha = 0.25f),
                spotColor = accent.copy(alpha = 0.25f)
            )
            .clip(shape)
            .background(palette.surface)
            .border(width = if (selected) 2.5.dp else 1.2.dp, color = borderColor, shape = shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .semantics { contentDescription = "Select ${theme.title} theme" }
    ) {
        theme.drawableResOrNull()?.let { resId ->
            Image(
                painter = painterResource(id = resId),
                contentDescription = theme.title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .background(Brush.verticalGradient(listOf(Color(0x88041122), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(92.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE005162E))))
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = theme.indexLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(JarvisRadii.pill))
                    .background(Color(0xAA061A36))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            if (selected) {
                Text(
                    text = "Active ✓",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Text(
                text = theme.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = theme.subtitle,
                color = Color(0xFFE0F2FE),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
