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
    val accent: Color = Color(0xFF2563EB),
    val cyan: Color = Color(0xFF0891B2),
    val emerald: Color = Color(0xFF059669),
    val onAccent: Color = Color(0xFFFFFFFF),
    val error: Color = Color(0xFFDC2626)
)

/** Mirah AI dark theme: deep navy canvas, slate-blue surfaces, cyan, blue & emerald accents. */
val DarkJarvisPalette = JarvisPalette(
    background = Color(0xFF050B16),
    surface = Color(0xFF0C172B),
    primary = Color(0xFFEFF6FF),
    secondary = Color(0xFF94A3B8),
    divider = Color(0xFF1C3052),
    accent = Color(0xFF3B82F6),
    cyan = Color(0xFF22D3EE),
    emerald = Color(0xFF10B981),
    onAccent = Color(0xFF041122),
    error = Color(0xFFF87171),
    isDark = true
)

/** Mirah AI light theme: crisp white canvas, cool mist surface, royal blue, cyan & emerald accents. */
val LightJarvisPalette = JarvisPalette(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF0F6FF),
    primary = Color(0xFF0B192C),
    secondary = Color(0xFF475569),
    divider = Color(0xFFD5E3F5),
    accent = Color(0xFF1D4ED8),
    cyan = Color(0xFF0891B2),
    emerald = Color(0xFF059669),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFB91C1C),
    isDark = false
)

val LocalJarvisPalette = staticCompositionLocalOf { DarkJarvisPalette }

object JarvisTypography {
    val bodyLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    )

    val titleLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    )

    val statusMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 1.6.sp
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
            val bgArgb = if (forceDarkSystemBars) Color(0xFF020712).toArgb() else palette.background.toArgb()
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
            onSecondary = palette.onAccent,
            tertiary = palette.emerald,
            onTertiary = palette.onAccent,
            background = palette.background,
            onBackground = palette.primary,
            surface = palette.surface,
            onSurface = palette.primary,
            surfaceVariant = palette.surface,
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
            surfaceVariant = palette.surface,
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
