package org.nayagram.mirahai.ui.home

import org.nayagram.mirahai.BuildConfig
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import org.nayagram.mirahai.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.ui.orb.JarvisOrb
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Mirah AI home: deep-navy glass canvas, animated 3D voice orb, real Live Voice states,
 * interrupt/end controls, and quick actions wired directly to real screens.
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
    onOpenChat: () -> Unit,
    liveVoiceState: LiveVoiceState = LiveVoiceState.DISCONNECTED,
    selectedPersonaName: String = "MIRAH AI",
    selectedVoice: String = "Kore",
    onStopSpeaking: () -> Unit = {},
    onOpenVoicePicker: () -> Unit = onOpenSettings,
    onOpenPersonaPicker: () -> Unit = onOpenSettings,
    onOpenIntegrations: () -> Unit = onOpenSettings
) {
    val palette = LocalJarvisPalette.current
    var debugVisible by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }

    val effectiveState = debugState ?: orbState
    val effectiveAudio = if (debugState != null) debugAudio else audioLevel.coerceIn(0f, 1f)
    val isErrorState = !transientError.isNullOrBlank() || liveVoiceState == LiveVoiceState.ERROR
    val isSessionActive = liveVoiceState.isSessionActive()

    val stateLabel = when {
        debugState != null -> effectiveState.statusLabel().uppercase()
        isErrorState -> LiveVoiceState.ERROR.name
        else -> liveVoiceState.name
    }
    val statusDetail = when {
        !transientError.isNullOrBlank() -> transientError
        debugState != null -> "preview: ${effectiveState.statusLabel()}"
        liveVoiceState == LiveVoiceState.CONNECTING -> "Establishing secure live voice session..."
        liveVoiceState == LiveVoiceState.LISTENING -> "Listening — speak naturally in Bangla, English, or Banglish"
        liveVoiceState == LiveVoiceState.THINKING -> "Processing your request..."
        liveVoiceState == LiveVoiceState.SPEAKING -> "Speaking — tap Stop speaking to interrupt"
        !hasApiKey -> "Chat is ready · Configure a Live Voice key in Settings"
        else -> "Ready · Tap the orb to start live voice"
    }
    val statusColor = when {
        isErrorState -> palette.error
        effectiveState == OrbState.LISTENING -> palette.emerald
        effectiveState == OrbState.SPEAKING -> palette.cyan
        effectiveState == OrbState.THINKING -> palette.accent
        else -> palette.secondary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.background,
                        palette.surface.copy(alpha = 0.94f),
                        palette.background
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.92f)
                .height(400.dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.06f),
                            palette.cyan.copy(alpha = if (palette.isDark) 0.06f else 0.03f),
                            palette.background.copy(alpha = 0f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.mirah_logo),
                        contentDescription = "Mirah AI logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(selectedPersonaName, style = JarvisTypography.titleLight.copy(fontSize = 18.sp), color = palette.primary)
                        Text(
                            "VOICE: ${selectedVoice.uppercase()}",
                            style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.2.sp),
                            color = palette.cyan
                        )
                    }
                }
                Text(
                    "⚙",
                    color = palette.primary,
                    fontSize = 20.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.divider, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSettings
                        )
                        .semantics { contentDescription = "Open settings" }
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                )
            }

            Spacer(Modifier.weight(0.55f))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = stateLabel,
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.4.sp),
                    color = statusColor
                )
            }

            Spacer(Modifier.height(14.dp))

            Box(contentAlignment = Alignment.Center) {
                JarvisOrb(
                    state = effectiveState,
                    audioLevel = effectiveAudio,
                    pulseEnabled = pulseEnabled,
                    isError = isErrorState && debugState == null,
                    onClick = onOrbTap,
                    modifier = Modifier.semantics {
                        contentDescription = if (isSessionActive) {
                            "Tap to stop Mirah AI live voice session"
                        } else {
                            "Tap to start Mirah AI live voice session"
                        }
                    }
                )
            }

            Spacer(Modifier.height(10.dp))

            if (isSessionActive || debugState != null) {
                AudioWaveformStrip(
                    level = effectiveAudio,
                    color = statusColor,
                    accent = palette.cyan
                )
                Spacer(Modifier.height(10.dp))
            }

            Text(
                statusDetail,
                style = JarvisTypography.bodyLight.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = if (isErrorState) palette.error else palette.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClick = if (BuildConfig.DEBUG) ({
                            debugVisible = !debugVisible
                            if (!debugVisible) debugState = null
                        }) else null
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            AnimatedVisibility(
                visible = isSessionActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    if (liveVoiceState == LiveVoiceState.SPEAKING) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.cyan.copy(alpha = 0.16f))
                                .border(1.dp, palette.cyan, RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onStopSpeaking
                                )
                                .semantics { contentDescription = "Stop speaking and continue listening" }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                "■  Stop speaking",
                                style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                                color = palette.cyan
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.error.copy(alpha = 0.14f))
                            .border(1.dp, palette.error.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onOrbTap
                            )
                            .semantics { contentDescription = "End live voice session" }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            "End session",
                            style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                            color = palette.error
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.65f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(
                    title = "Assistants",
                    subtitle = selectedPersonaName.substringBefore(" "),
                    onClick = onOpenPersonaPicker,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Voices",
                    subtitle = selectedVoice,
                    onClick = onOpenVoicePicker,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Integrations",
                    subtitle = "Manage",
                    onClick = onOpenIntegrations,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(palette.accent, palette.cyan)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenChat
                        )
                        .semantics { contentDescription = "Open Mirah AI chat" }
                        .padding(vertical = 14.dp, horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✦  Chat with Mirah", color = palette.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(2.dp))
                    Text("Text · Images · Files", color = palette.onAccent.copy(alpha = 0.85f), fontSize = 10.sp)
                }
                Column(
                    modifier = Modifier
                        .weight(0.7f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSettings
                        )
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Settings", color = palette.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(2.dp))
                    Text("Configure", color = palette.secondary, fontSize = 10.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "BANGLA · ENGLISH · BANGLISH   •   FIREBASE AI",
                style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 0.9.sp),
                color = palette.secondary.copy(alpha = 0.82f),
                textAlign = TextAlign.Center
            )

            if (BuildConfig.DEBUG && debugVisible) {
                Spacer(Modifier.height(8.dp))
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OrbState.entries.forEach { stateOption ->
                            val selected = effectiveState == stateOption
                            Text(
                                stateOption.statusLabel(),
                                style = JarvisTypography.statusMono.copy(fontSize = 9.sp),
                                color = if (selected) palette.cyan else palette.secondary,
                                modifier = Modifier
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        debugState = if (debugState == stateOption) null else stateOption
                                    }
                                    .padding(vertical = 3.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            value = debugAudio,
                            onValueChange = { debugAudio = it },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.cyan,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = palette.divider
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (pulseEnabled) "pulse:on" else "pulse:off",
                            style = JarvisTypography.statusMono.copy(fontSize = 9.sp),
                            color = palette.emerald,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { pulseEnabled = !pulseEnabled }
                                .padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = palette.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
            color = palette.cyan,
            maxLines = 1
        )
    }
}

@Composable
private fun AudioWaveformStrip(
    level: Float,
    color: Color,
    accent: Color
) {
    val weights = remember { listOf(0.38f, 0.62f, 0.9f, 1.0f, 0.78f, 1.0f, 0.9f, 0.62f, 0.38f) }
    val clamped = level.coerceIn(0.08f, 1f)
    Row(
        modifier = Modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        weights.forEachIndexed { index, weight ->
            val barHeight = (5f + 19f * clamped * weight).dp
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (index % 2 == 0) color else accent)
            )
        }
    }
}
