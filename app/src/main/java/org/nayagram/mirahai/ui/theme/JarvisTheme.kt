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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class JarvisPalette(
    val background: Color,
    val backgroundMid: Color,
    val backgroundTint: Color,
    val primary: Color,
    val secondary: Color,
    val muted: Color,
    val divider: Color,
    val isDark: Boolean,
    val surface: Color,
    val surfaceElevated: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val accent: Color = Color(0xFF2563EB),
    val cyan: Color = Color(0xFF06B6D4),
    val emerald: Color = Color(0xFF10B981),
    val lavender: Color = Color(0xFF8B5CF6),
    val onAccent: Color = Color(0xFFFFFFFF),
    val error: Color = Color(0xFFDC2626),
    val errorSurface: Color = Color(0xFFFFF1F2)
)

/**
 * Default bright luxury glassmorphism palette:
 * Soft White, Light Ice Blue, Royal Blue, Neon Cyan, Emerald Green, and subtle Lavender.
 */
val LightJarvisPalette = JarvisPalette(
    background = Color(0xFFF5F9FF),
    backgroundMid = Color(0xFFEAF3FF),
    backgroundTint = Color(0xFFF2EEFF),
    primary = Color(0xFF0E203C),
    secondary = Color(0xFF435B7D),
    muted = Color(0xFF647896),
    divider = Color(0xFFD5E4F7),
    isDark = false,
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF0F6FF),
    glassSurface = Color(0xDCFFFFFF),
    glassBorder = Color(0xF0FFFFFF),
    glassHighlight = Color(0x242563EB),
    accent = Color(0xFF2563EB),
    cyan = Color(0xFF06B6D4),
    emerald = Color(0xFF059669),
    lavender = Color(0xFF7C3AED),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFDC2626),
    errorSurface = Color(0xFFFFF1F2)
)

/**
 * Refined optional Dark Glass palette (never forced as default).
 * Luminous deep sapphire, frosted navy glass, crisp ice ink.
 */
val DarkJarvisPalette = JarvisPalette(
    background = Color(0xFF0B1E3D),
    backgroundMid = Color(0xFF102A54),
    backgroundTint = Color(0xFF18244D),
    primary = Color(0xFFF8FAFC),
    secondary = Color(0xFFCBD9ED),
    muted = Color(0xFF93ABC9),
    divider = Color(0xFF26497A),
    isDark = true,
    surface = Color(0xFF132D58),
    surfaceElevated = Color(0xFF19396E),
    glassSurface = Color(0xBA14305E),
    glassBorder = Color(0x47FFFFFF),
    glassHighlight = Color(0x3322D3EE),
    accent = Color(0xFF3B82F6),
    cyan = Color(0xFF22D3EE),
    emerald = Color(0xFF10B981),
    lavender = Color(0xFFA78BFA),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFFB7185),
    errorSurface = Color(0xFF4C1D24)
)

val LocalJarvisPalette = staticCompositionLocalOf { LightJarvisPalette }

object JarvisSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val section = 28.dp
}

object JarvisRadii {
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val pill = 999.dp
}

object JarvisTypography {
    val displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp
    )
    val titleLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp
    )
    val sectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    )
    val bodyLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    )
    val bodyMuted = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val statusMono = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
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
            val bgArgb = if (forceDarkSystemBars) Color(0xFF0A1D3D).toArgb() else palette.background.toArgb()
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
