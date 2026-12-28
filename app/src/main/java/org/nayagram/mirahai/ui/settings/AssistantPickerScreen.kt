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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        AssistantPersona.values().forEach { persona ->
            val selected = persona == selectedPersona
            val shape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .border(1.dp, if (selected) palette.accent else palette.divider, shape)
                    .background(palette.surface, shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onSelectPersona(persona)
                    }.padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(persona.displayName, style = JarvisTypography.titleLight, color = palette.primary)
                    Text(
                        if (selected) "ACTIVE  ✓" else "SELECT",
                        style = JarvisTypography.statusMono,
                        color = if (selected) palette.cyan else palette.secondary
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(persona.style, style = JarvisTypography.bodyLight, color = palette.secondary)
                Spacer(Modifier.height(12.dp))
                Text("VOICE  ·  ${persona.voiceName.uppercase()}", style = JarvisTypography.statusMono, color = palette.accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "You can still customize the voice separately in Voice settings.",
            style = JarvisTypography.bodyLight, color = palette.secondary
        )
    }
}