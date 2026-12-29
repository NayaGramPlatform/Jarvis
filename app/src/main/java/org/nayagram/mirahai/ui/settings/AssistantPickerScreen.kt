package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        SettingsTopBar(title = "choose your assistant", backLabel = "done", onBack = onBack)
        Spacer(Modifier.height(10.dp))
        Text(
            "THREE AI CHARACTERS",
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
            color = palette.cyan
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "MIRAH AI, AZIR AI এবং MAYA AI থেকে আপনার পছন্দের চরিত্র নির্বাচন করুন। সব চরিত্র গল্প, ব্যাখ্যা ও প্রশ্নের সম্পূর্ণ উত্তর দেবে।",
            style = JarvisTypography.bodyLight.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = palette.secondary
        )
        Spacer(Modifier.height(20.dp))

        orderedPersonas.forEachIndexed { index, persona ->
            val selected = persona == selectedPersona
            val shape = RoundedCornerShape(22.dp)
            val cardBorder = if (selected) Color(0xFF22D3EE) else palette.divider
            val cardBg = if (selected) {
                Brush.linearGradient(
                    if (palette.isDark) listOf(Color(0xFF0A2E5C), Color(0xFF071F40))
                    else listOf(Color(0xFFE0F2FE), Color(0xFFF0FDF4))
                )
            } else {
                Brush.linearGradient(listOf(palette.surface, palette.surface))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .clip(shape)
                    .background(cardBg, shape)
                    .border(width = if (selected) 2.dp else 1.dp, color = cardBorder, shape = shape)
                    .clickable { onSelectPersona(persona) }
                    .padding(18.dp)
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
                        PersonaAvatarBadge(persona = persona, size = 54.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = persona.displayName,
                                style = JarvisTypography.titleLight.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                                color = palette.primary
                            )
                            Text(
                                text = if (index == 0) "${persona.roleLabel} · DEFAULT" else persona.roleLabel,
                                style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                                color = if (index == 0) Color(0xFF10B981) else palette.secondary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF0284C7) else palette.background.copy(alpha = 0.6f))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else palette.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selected) "ACTIVE ✓" else "SELECT",
                            color = if (selected) Color.White else palette.secondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = persona.style,
                    style = JarvisTypography.bodyLight.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = palette.secondary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VOICE · ${persona.voiceName.uppercase()}",
                        style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                        color = if (selected) Color(0xFF22D3EE) else palette.accent
                    )
                    Text(
                        text = if (persona == AssistantPersona.MIRAH) "Logo Active" else "Custom Emblem",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (persona == AssistantPersona.MIRAH) Color(0xFF34D399) else palette.secondary
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "You can also switch voices independently in Voice settings.",
            style = JarvisTypography.bodyLight.copy(fontSize = 13.sp),
            color = palette.secondary
        )
    }
}
