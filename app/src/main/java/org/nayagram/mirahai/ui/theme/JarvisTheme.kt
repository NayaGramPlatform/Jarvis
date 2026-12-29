package org.nayagram.mirahai.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class JarvisPalette(
    val background: Color,
    val primary: Color,
    val secondary: Color,
    val divider: Color,
    val isDark: Boolean,
    val surface: Color = background,
    val surfaceElevated: Color = surface,
    val accent: Color = Color(0xFF2563EB),
    val cyan: Color = Color(0xFF22D3EE),
    val emerald: Color = Color(0xFF10B981),
    val onAccent: Color = Color(0xFFFFFFFF),
    val error: Color = Color(0xFFEF4444)
)

/**
 * Brighter Jarvis Identity palette: vivid Royal Blue, luminous Neon Cyan,
 * Emerald Green accents, Deep Navy contrast panels (never pitch black),
 * and crisp white/light-blue readable text.
 */
val DarkJarvisPalette = JarvisPalette(
    background = Color(0xFF0A2145),
    surface = Color(0xFF102F5E),
    surfaceElevated = Color(0xFF163D77),
    primary = Color(0xFFF8FAFC),
    secondary = Color(0xFFBAE6FD),
    divider = Color(0xFF2B6CB0),
    accent = Color(0xFF2563EB),
    cyan = Color(0xFF22D3EE),
    emerald = Color(0xFF10B981),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFFF6B6B),
    isDark = true
)

/** Luminous light palette for high-daylight readability. */
val LightJarvisPalette = JarvisPalette(
    background = Color(0xFFF4F9FF),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE6F2FF),
    primary = Color(0xFF081E3D),
    secondary = Color(0xFF335680),
    divider = Color(0xFFBFDBFE),
    accent = Color(0xFF2563EB),
    cyan = Color(0xFF06B6D4),
    emerald = Color(0xFF059669),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFDC2626),
    isDark = false
)

val LocalJarvisPalette = staticCompositionLocalOf { DarkJarvisPalette }

object JarvisTypography {
    val bodyLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    )
    val titleLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    )
    val statusMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 1.4.sp
    )
}

@Composable
fun JarvisTheme(
    isDark: Boolean,
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (isDark) DarkJarvisPalette else LightJarvisPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            val useDarkBars = isDark || forceDarkSystemBars
            val bgArgb = if (forceDarkSystemBars) Color(0xFF071A38).toArgb() else palette.background.toArgb()
            window.statusBarColor = bgArgb
            window.navigationBarColor = bgArgb
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDarkBars
            controller.isAppearanceLightNavigationBars = !useDarkBars
        }
    }

    val materialColors = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.cyan,
            onSecondary = Color(0xFF042235),
            tertiary = palette.emerald,
            onTertiary = Color(0xFF03281A),
            background = palette.background,
            onBackground = palette.primary,
            surface = palette.surface,
            onSurface = palette.primary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.secondary,
            outline = palette.divider,
            error = palette.error
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.cyan,
            onSecondary = Color.White,
            tertiary = palette.emerald,
            onTertiary = Color.White,
            background = palette.background,
            onBackground = palette.primary,
            surface = palette.surface,
            onSurface = palette.primary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.secondary,
            outline = palette.divider,
            error = palette.error
        )
    }

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = materialColors,
            content = content
        )
    }
}
