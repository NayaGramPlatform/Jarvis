package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.MirahSwitch
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    val palette = LocalJarvisPalette.current
    val onePx = with(LocalDensity.current) { 1.toDp() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(onePx)
            .background(palette.divider.copy(alpha = 0.75f))
    )
}

@Composable
fun SettingsTopBar(
    title: String,
    backLabel: String = "Back",
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MirahIconCircleButton(label = "←", size = 44.dp, onClick = onBack)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title.replaceFirstChar { it.uppercase() },
            style = JarvisTypography.titleLight,
            color = palette.primary
        )
    }
}

@Composable
fun MonochromeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    MirahSwitch(checked = checked, onCheckedChange = onCheckedChange)
}
