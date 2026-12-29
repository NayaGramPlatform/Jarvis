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
import org.nayagram.mirahai.ui.home.accentColor
import org.nayagram.mirahai.ui.home.drawableResOrNull
import org.nayagram.mirahai.ui.home.secondaryColor
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Dedicated Jarvis-style theme gallery for switching between the 4 custom Mirah AI
 * illustrated conversation scenes and the optional minimal orbital console.
 */
@Composable
fun ThemePickerScreen(
    selectedTheme: MirahSceneTheme,
    isDarkTheme: Boolean,
    onSelectTheme: (MirahSceneTheme) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val bgTop = Color(0xFF030914)
    val bgMid = Color(0xFF061326)
    val bgBottom = Color(0xFF020710)
    val portraitThemes = remember { MirahSceneTheme.PORTRAIT_THEMES }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "←  Home",
                    style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 1.0.sp),
                    color = Color(0xFF22D3EE),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0C1E38).copy(alpha = 0.85f))
                        .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
                Text(
                    text = "SCENE MATRIX",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 2.0.sp),
                    color = Color(0xFF7DD3FC)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Mirah AI Themes",
                style = JarvisTypography.titleLight.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                color = Color(0xFFEFF6FF)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Choose your live conversation stage. Selected theme animates with breathing motion, ambient particles, and voice-reactive energy rings.",
                style = JarvisTypography.bodyLight.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = Color(0xFF94A3B8)
            )

            Spacer(Modifier.height(20.dp))

            // 2x2 Visual Portrait Gallery
            for (rowIndex in 0 until portraitThemes.size step 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThemePortraitCard(
                        theme = portraitThemes[rowIndex],
                        selected = portraitThemes[rowIndex] == selectedTheme,
                        onClick = { onSelectTheme(portraitThemes[rowIndex]) },
                        modifier = Modifier.weight(1f)
                    )
                    if (rowIndex + 1 < portraitThemes.size) {
                        ThemePortraitCard(
                            theme = portraitThemes[rowIndex + 1],
                            selected = portraitThemes[rowIndex + 1] == selectedTheme,
                            onClick = { onSelectTheme(portraitThemes[rowIndex + 1]) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(6.dp))

            // Minimal HUD option
            val minimalSelected = selectedTheme == MirahSceneTheme.MINIMAL_HUD
            val minimalBorder by animateColorAsState(
                targetValue = if (minimalSelected) Color(0xFF22D3EE) else Color(0xFF1E3A5F),
                animationSpec = tween(220),
                label = "minimal_border"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (minimalSelected) Color(0xFF0A2540).copy(alpha = 0.92f)
                        else Color(0xFF07162A).copy(alpha = 0.85f)
                    )
                    .border(if (minimalSelected) 1.5.dp else 1.dp, minimalBorder, RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectTheme(MirahSceneTheme.MINIMAL_HUD) }
                    .semantics { contentDescription = "Select Minimal HUD theme" }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFF22D3EE).copy(alpha = 0.45f), Color(0xFF041122))
                                )
                            )
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "05",
                            style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                            color = Color(0xFFE0F2FE)
                        )
                    }
                    Column {
                        Text(
                            text = MirahSceneTheme.MINIMAL_HUD.title,
                            color = Color(0xFFEFF6FF),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = MirahSceneTheme.MINIMAL_HUD.subtitle,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = if (minimalSelected) "ACTIVE ✓" else "SELECT",
                    style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.0.sp),
                    color = if (minimalSelected) Color(0xFF22D3EE) else Color(0xFF64748B)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Secondary app surfaces polarity toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF07162A).copy(alpha = 0.75f))
                    .border(1.dp, Color(0xFF1C3558), RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggleDarkMode(!isDarkTheme) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Interface mode (Settings & Chat)",
                        color = Color(0xFFEFF6FF),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isDarkTheme) "Jarvis Navy Dark (recommended)" else "Clean Light",
                        color = if (palette.isDark) Color(0xFF7DD3FC) else Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = if (isDarkTheme) "DARK" else "LIGHT",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.1.sp),
                    color = Color(0xFF22D3EE),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0C2340))
                        .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Tap any theme to apply immediately to your live stage.",
                style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                color = Color(0xFF64748B)
            )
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
    val accent = theme.accentColor()
    val secondary = theme.secondaryColor()
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent else Color(0xFF1C3558),
        animationSpec = tween(220),
        label = "theme_card_border"
    )
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .aspectRatio(0.68f)
            .clip(shape)
            .background(Color(0xFF061326))
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = shape)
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

        // Subtle top index + active badge scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xCC020814), Color.Transparent)
                    )
                )
        )

        // Bottom label glass scrim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(92.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE8020A19))
                    )
                )
        )

        // Index & Active status row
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
                style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                color = Color(0xFFE0F2FE),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA041122))
                    .border(1.dp, secondary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
            if (selected) {
                Text(
                    text = "ACTIVE ✓",
                    style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 0.9.sp),
                    color = Color(0xFF041122),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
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
                color = Color(0xFFEFF6FF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = theme.subtitle,
                color = if (selected) accent else Color(0xFFCBD5E1),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
