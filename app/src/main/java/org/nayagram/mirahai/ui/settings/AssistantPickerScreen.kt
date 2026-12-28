package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun AssistantPickerScreen(
    selectedPersona: AssistantPersona,
    onSelectPersona: (AssistantPersona) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier.fillMaxSize().background(palette.background)
            .safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "choose your assistant", backLabel = "done", onBack = onBack)
        Spacer(Modifier.height(8.dp))
        Text("THREE DISTINCT PERSONALITIES", style = JarvisTypography.statusMono, color = palette.cyan)
        Spacer(Modifier.height(8.dp))
        Text(
            "Choose the assistant you want to talk with. Your choice is saved automatically.",
            style = JarvisTypography.bodyLight, color = palette.secondary
        )
        Spacer(Modifier.height(22.dp))
        AssistantPersona.values().forEachIndexed { index, persona ->
            val selected = persona == selectedPersona
            val shape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 13.dp)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) palette.accent else palette.divider,
                        shape = shape
                    )
                    .background(
                        if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.12f else 0.06f) else palette.surface,
                        shape
                    )
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onSelectPersona(persona)
                    }.padding(19.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text(
                            "0${index + 1}",
                            style = JarvisTypography.statusMono,
                            color = palette.cyan,
                            modifier = Modifier.border(1.dp, palette.divider, RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 7.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(persona.displayName, style = JarvisTypography.titleLight, color = palette.primary)
                            Text("PERSONALITY PROFILE", style = JarvisTypography.statusMono.copy(fontSize = 8.sp), color = palette.secondary)
                        }
                    }
                    Text(
                        if (selected) "ACTIVE  ✓" else "CHOOSE",
                        style = JarvisTypography.statusMono.copy(fontSize = 9.sp),
                        color = if (selected) palette.cyan else palette.secondary
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(persona.style, style = JarvisTypography.bodyLight, color = palette.secondary)
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("VOICE  ·  ${persona.voiceName.uppercase()}", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.accent)
                    if (selected) Text("✓ SELECTED", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "You can still customize the voice separately in Voice settings.",
            style = JarvisTypography.bodyLight, color = palette.secondary
        )
    }
}