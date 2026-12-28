package org.nayagram.mirahai.ui.home

import org.nayagram.mirahai.BuildConfig
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.ui.orb.JarvisOrb
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Mirah AI home: immersive gradient canvas, animated voice orb and clear primary actions.
 * The orb remains the real session control; decorative elements never simulate connection state.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    orbState: OrbState,
    audioLevel: Float,
    hasApiKey: Boolean,
    transientError: String?,
    onOrbTap: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var debugVisible by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }

    val effectiveState = debugState ?: orbState
    val effectiveAudio = if (debugState != null) debugAudio else audioLevel
    val statusText = when {
        !transientError.isNullOrBlank() -> transientError
        debugState != null -> effectiveState.statusLabel()
        !hasApiKey -> "Chat is ready · Configure a Live Voice key in Settings"
        else -> effectiveState.statusLabel()
    }
    val statusColor = when {
        !transientError.isNullOrBlank() -> palette.error
        effectiveState == OrbState.LISTENING -> palette.cyan
        effectiveState == OrbState.SPEAKING -> palette.accent
        else -> palette.secondary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.background, palette.surface.copy(alpha = 0.96f), palette.background)))
            .safeDrawingPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.88f)
                .height(390.dp)
                .background(
                    Brush.radialGradient(
                        listOf(palette.accent.copy(alpha = if (palette.isDark) 0.13f else 0.07f), palette.cyan.copy(alpha = 0.035f), palette.background.copy(alpha = 0f))
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.clip(CircleShape)
                            .background(Brush.linearGradient(listOf(palette.accent, palette.cyan)))
                            .padding(9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("M", color = palette.onAccent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    Column {
                        Text("MIRAH AI", style = JarvisTypography.titleLight, color = palette.primary)
                        Text("YOUR INTELLIGENT COMPANION", style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 1.sp), color = palette.secondary)
                    }
                }
                Text(
                    "⚙", color = palette.primary, fontSize = 21.sp,
                    modifier = Modifier.clip(CircleShape).background(palette.surface)
                        .border(1.dp, palette.divider, CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenSettings)
                        .semantics { contentDescription = "Open settings" }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }

            Spacer(Modifier.weight(0.72f))
            Text("A smarter way to connect", color = palette.primary, style = JarvisTypography.titleLight.copy(fontSize = 22.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(7.dp))
            Text("Talk naturally. Think freely. Explore more.", color = palette.secondary, style = JarvisTypography.bodyLight.copy(fontSize = 13.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.clip(CircleShape)
                        .background(Brush.radialGradient(listOf(palette.cyan.copy(alpha = 0.10f), palette.accent.copy(alpha = 0.07f), palette.background.copy(alpha = 0f))))
                        .padding(20.dp)
                )
                JarvisOrb(
                    state = effectiveState, audioLevel = effectiveAudio, pulseEnabled = pulseEnabled,
                    onClick = onOrbTap,
                    modifier = Modifier.semantics { contentDescription = "Tap to start or stop Mirah AI live voice session" }
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                statusText, style = JarvisTypography.statusMono.copy(letterSpacing = 0.8.sp),
                color = statusColor, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().combinedClickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                    onClick = {}, onLongClick = if (BuildConfig.DEBUG) ({ debugVisible = !debugVisible; if (!debugVisible) debugState = null }) else null
                ).padding(horizontal = 8.dp, vertical = 8.dp)
            )
            Text(
                "TAP THE ORB TO " + (if (effectiveState == OrbState.STANDBY) "START" else "CONTROL") + " LIVE VOICE",
                style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.1.sp),
                color = palette.secondary.copy(alpha = 0.82f), textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(0.78f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(palette.accent, palette.accent.copy(alpha = 0.82f))))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenChat)
                        .semantics { contentDescription = "Open Mirah AI chat" }
                        .padding(vertical = 15.dp, horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✦  Chat with Mirah", color = palette.onAccent, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text("Text · Images · Files", color = palette.onAccent.copy(alpha = 0.82f), fontSize = 10.sp)
                }
                Column(
                    modifier = Modifier.weight(0.72f).clip(RoundedCornerShape(18.dp))
                        .background(palette.surface).border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenSettings)
                        .padding(vertical = 15.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Settings", color = palette.primary, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text("Personalize", color = palette.secondary, fontSize = 10.sp)
                }
            }

            Spacer(Modifier.height(13.dp))
            Text("BENGALI  ·  ENGLISH     •     POWERED BY FIREBASE AI", style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 0.8.sp), color = palette.secondary.copy(alpha = 0.8f), textAlign = TextAlign.Center)

            if (BuildConfig.DEBUG && debugVisible) {
                Spacer(Modifier.height(8.dp))
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OrbState.entries.forEach { stateOption ->
                            val selected = effectiveState == stateOption
                            Text(stateOption.statusLabel(), style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = if (selected) palette.accent else palette.secondary,
                                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    debugState = if (debugState == stateOption) null else stateOption
                                }.padding(vertical = 3.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(value = debugAudio, onValueChange = { debugAudio = it },
                            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent, inactiveTrackColor = palette.divider),
                            modifier = Modifier.weight(1f))
                        Text(if (pulseEnabled) "pulse:on" else "pulse:off", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan,
                            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pulseEnabled = !pulseEnabled }.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}
