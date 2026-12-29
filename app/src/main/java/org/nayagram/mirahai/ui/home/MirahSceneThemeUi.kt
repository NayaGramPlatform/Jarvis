package org.nayagram.mirahai.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import org.nayagram.mirahai.R
import org.nayagram.mirahai.data.MirahSceneTheme

@DrawableRes
fun MirahSceneTheme.drawableResOrNull(): Int? = when (this) {
    MirahSceneTheme.NEON_RING -> R.drawable.theme_mirah_studio
    MirahSceneTheme.CITY_NIGHT -> R.drawable.theme_mirah_city
    MirahSceneTheme.CRESCENT_STUDIO -> R.drawable.theme_mirah_moon
    MirahSceneTheme.SCHOLAR_DESK -> R.drawable.theme_mirah_desk
    MirahSceneTheme.MINIMAL_HUD -> null
}

fun MirahSceneTheme.accentColor(): Color = Color(accentHex)
fun MirahSceneTheme.secondaryColor(): Color = Color(secondaryHex)
fun MirahSceneTheme.glowColor(): Color = Color(glowHex)
