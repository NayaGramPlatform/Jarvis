package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun AssistantPickerScreen(
    selectedPersona: AssistantPersona,
    onSelectPersona: (AssistantPersona) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val orderedPersonas = AssistantPersona.entries

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsTopBar(title = "Assistants", backLabel = "Done", onBack = onBack)

            MirahSectionHeader(
                title = "Choose your AI character",
                subtitle = "Mirah AI, Maya AI, and Azir AI share identical tools, voice, memory, and Android actions. Only personality, artwork, and voice differ."
            )

            orderedPersonas.forEachIndexed { index, persona ->
                val selected = persona == selectedPersona
                val capProfile = SharedCapabilityEngine.resolveFor(persona)
                val personaAccent = when (persona) {
                    AssistantPersona.MIRAH -> palette.accent
                    AssistantPersona.JARIF -> palette.lavender
                    AssistantPersona.AZIR -> palette.emerald
                }
                MirahGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(JarvisRadii.xl),
                    accentBorder = if (selected) personaAccent else null,
                    contentPadding = 18.dp,
                    elevation = if (selected) 10.dp else 5.dp,
                    onClick = { onSelectPersona(persona) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            PersonaAvatarBadge(persona = persona, size = 56.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = BrandTypography.formatDisplayName(persona.displayName),
                                    style = JarvisTypography.titleLight.copy(fontSize = 20.sp),
                                    color = palette.primary
                                )
                                Text(
                                    text = if (index == 0) "${persona.roleLabel} · Default" else persona.roleLabel,
                                    style = JarvisTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (index == 0) palette.emerald else palette.secondary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(
                                    if (selected) Brush.horizontalGradient(listOf(palette.accent, palette.cyan))
                                    else Brush.horizontalGradient(listOf(palette.surfaceElevated, palette.surfaceElevated))
                                )
                                .border(1.dp, if (selected) Color.Transparent else palette.divider, RoundedCornerShape(JarvisRadii.pill))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (selected) "Active ✓" else "Select",
                                color = if (selected) Color.White else palette.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = persona.style,
                        style = JarvisTypography.bodyMuted,
                        color = palette.secondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Voice: ${persona.voiceName}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                        }
                        Text(
                            text = "Equal Power · ${capProfile.eligibleActionCount} Tools",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.emerald
                        )
                    }
                }
            }

            Text(
                text = "You can also switch voices independently inside Settings → Voice.",
                style = JarvisTypography.bodyMuted,
                color = palette.muted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}
