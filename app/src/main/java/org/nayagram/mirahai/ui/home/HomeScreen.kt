package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MirahMoodPolicy
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.orb.JarvisOrb
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Mirah AI Phase 5 Home Screen — Bright Luxury Glassmorphism AI Command Center.
 * Keeps all live voice, character theme, Neural Core, Profile, Chat, and Settings
 * actions accessible with large readable touch targets and calm visual hierarchy.
 */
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
    phoneTaskRunning: Boolean = false,
    selectedPersonaName: String = "MIRAH AI",
    selectedVoice: String = "Kore",
    sceneTheme: MirahSceneTheme = MirahSceneTheme.DEFAULT,
    savedMemoryCount: Int = 0,
    memoryEnabled: Boolean = false,
    onStopSpeaking: () -> Unit = {},
    onOpenVoicePicker: () -> Unit = onOpenSettings,
    onOpenPersonaPicker: () -> Unit = onOpenSettings,
    onOpenIntegrations: () -> Unit = onOpenSettings,
    onOpenThemePicker: () -> Unit = onOpenSettings,
    onOpenNeuralBrain: () -> Unit = onOpenSettings,
    onOpenProfile: () -> Unit = onOpenSettings,
    selectedPersona: AssistantPersona = AssistantPersona.MIRAH,
    reducedMotion: Boolean = false
) {
    val palette = LocalJarvisPalette.current
    val hasPortraitStage = sceneTheme.drawableResOrNull() != null
    var wasTaskRunning by remember { mutableStateOf(false) }
    var showSuccessPulse by remember { mutableStateOf(false) }

    val isErrorState = !transientError.isNullOrBlank() || liveVoiceState == LiveVoiceState.ERROR
    LaunchedEffect(phoneTaskRunning, isErrorState) {
        if (wasTaskRunning && !phoneTaskRunning && !isErrorState) {
            showSuccessPulse = true
            delay(1400L)
            showSuccessPulse = false
        }
        wasTaskRunning = phoneTaskRunning
    }

    val effectiveState = when {
        isErrorState -> OrbState.ERROR
        phoneTaskRunning -> OrbState.EXECUTING
        showSuccessPulse -> OrbState.SUCCESS
        else -> orbState
    }
    val isVoiceActive = liveVoiceState.isSessionActive() ||
        liveVoiceState == LiveVoiceState.CONNECTING ||
        effectiveState == OrbState.LISTENING ||
        effectiveState == OrbState.THINKING ||
        effectiveState == OrbState.SPEAKING
    val effectiveAudio = if (effectiveState == OrbState.LISTENING || effectiveState == OrbState.SPEAKING) {
        audioLevel.coerceIn(0f, 1f)
    } else 0f

    val animTime by rememberLifecycleAnimationTime(
        active = !reducedMotion && (isVoiceActive || !hasPortraitStage),
        targetFps = 30
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            isErrorState -> palette.error
            phoneTaskRunning -> Color(0xFFF59E0B)
            effectiveState == OrbState.LISTENING || effectiveState == OrbState.SUCCESS -> palette.emerald
            effectiveState == OrbState.SPEAKING -> palette.cyan
            liveVoiceState == LiveVoiceState.CONNECTING || effectiveState == OrbState.THINKING -> palette.accent
            else -> palette.accent
        },
        animationSpec = tween(220),
        label = "homeStatusColor"
    )

    val statusLabel = when {
        !transientError.isNullOrBlank() -> transientError.replaceFirstChar { it.uppercase() }
        !hasApiKey -> "Setup AI provider in Profile"
        phoneTaskRunning -> "Working on your request…"
        liveVoiceState == LiveVoiceState.CONNECTING -> "Connecting voice…"
        effectiveState == OrbState.LISTENING -> "Listening — speak Bangla or English"
        effectiveState == OrbState.THINKING -> "Thinking…"
        effectiveState == OrbState.SPEAKING -> "Speaking — tap Stop to interrupt"
        effectiveState == OrbState.SUCCESS -> "Completed"
        else -> "Ready to help"
    }

    // Use frosted glass background for Minimal HUD, or animated portrait stage for Themes 01-04
    Box(modifier = Modifier.fillMaxSize()) {
        if (hasPortraitStage) {
            MirahCharacterStage(
                sceneTheme = sceneTheme,
                liveVoiceState = liveVoiceState,
                mood = MirahMoodPolicy.resolve(
                    liveVoiceState = liveVoiceState,
                    hasError = isErrorState,
                    audioLevel = effectiveAudio
                ),
                audioLevel = effectiveAudio,
                reducedMotion = reducedMotion,
                modifier = Modifier.fillMaxSize()
            )
            // Soft luminous gradient scrims so glass controls remain effortless to read
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to (if (palette.isDark) Color(0xA6081730) else Color(0x88F5FAFF)),
                                0.18f to Color.Transparent,
                                0.56f to Color.Transparent,
                                0.80f to (if (palette.isDark) Color(0xCC0A1D3D) else Color(0xCEF4F9FF)),
                                1.0f to (if (palette.isDark) Color(0xF00A1D3D) else Color(0xF2F4F9FF))
                            )
                        )
                    )
            )
        } else {
            MirahGlassBackground(modifier = Modifier.fillMaxSize()) {}
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val compactHeight = maxHeight < 680.dp
            val orbSize = when {
                compactHeight -> 124.dp
                hasPortraitStage -> 132.dp
                else -> 176.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ── Top Navigation Bar ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MirahGlassCard(
                        shape = RoundedCornerShape(JarvisRadii.pill),
                        elevation = 6.dp,
                        contentPadding = 6.dp,
                        onClick = onOpenProfile
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PersonaAvatarBadge(persona = selectedPersona, size = 38.dp)
                            Column {
                                Text(
                                    text = selectedPersonaName,
                                    color = palette.primary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedVoice} · ${sceneTheme.title}",
                                    color = palette.secondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MirahIconCircleButton(
                            label = "◎",
                            size = 44.dp,
                            tint = palette.accent,
                            onClick = onOpenNeuralBrain
                        )
                        MirahIconCircleButton(
                            label = "⚙",
                            size = 44.dp,
                            tint = palette.primary,
                            onClick = onOpenSettings
                        )
                    }
                }

                // Breathing space so character face remains completely unobstructed on Themes 01-04
                Spacer(
                    modifier = Modifier.height(
                        when {
                            hasPortraitStage && compactHeight -> 120.dp
                            hasPortraitStage -> 210.dp
                            compactHeight -> 24.dp
                            else -> 52.dp
                        }
                    )
                )

                // ── Center Voice Core Hero ──
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!hasPortraitStage) {
                        Text(
                            text = "How can I help you today?",
                            color = palette.primary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Crisp glass status pill
                    Row(
                        modifier = Modifier
                            .shadow(6.dp, RoundedCornerShape(JarvisRadii.pill), ambientColor = statusColor.copy(alpha = 0.2f))
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(palette.glassSurface)
                            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(JarvisRadii.pill))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusLabel,
                            color = palette.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Signature Voice Core Orb inside subtle luminous halo
                    Box(
                        modifier = Modifier
                            .size(orbSize + 24.dp)
                            .clip(CircleShape)
                            .clickable { onOrbTap() },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            val pulse = if (reducedMotion) 1f else 0.94f + kotlin.math.sin(animTime * 1.6f) * 0.05f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        statusColor.copy(alpha = if (palette.isDark) 0.28f else 0.22f),
                                        palette.cyan.copy(alpha = 0.08f),
                                        Color.Transparent
                                    ),
                                    center = Offset(r, r),
                                    radius = r * pulse
                                ),
                                radius = r * pulse,
                                center = Offset(r, r)
                            )
                        }
                        JarvisOrb(
                            orbState = effectiveState,
                            audioLevel = effectiveAudio,
                            modifier = Modifier.size(orbSize)
                        )
                    }

                    AnimatedVisibility(visible = !isVoiceActive, enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            text = "Tap the orb to start live voice",
                            color = palette.secondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    AnimatedVisibility(visible = isVoiceActive, enter = fadeIn(), exit = fadeOut()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (effectiveState == OrbState.SPEAKING) {
                                MirahSecondaryButton(
                                    text = "Stop speaking",
                                    textColor = palette.primary,
                                    onClick = onStopSpeaking
                                )
                            }
                            MirahPrimaryButton(
                                text = "End session",
                                accentStart = Color(0xFFE11D48),
                                accentEnd = Color(0xFFF43F5E),
                                onClick = onOrbTap
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // ── Bottom Luxury Glass Command Deck ──
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Neural Core Preview Card
                    MirahGlassCard(
                        contentPadding = 14.dp,
                        elevation = 8.dp,
                        accentBorder = palette.cyan.copy(alpha = if (palette.isDark) 0.45f else 0.35f),
                        onClick = onOpenNeuralBrain
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(palette.accent.copy(alpha = 0.22f), palette.cyan.copy(alpha = 0.28f))
                                            )
                                        )
                                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("◈", color = palette.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(
                                        text = "Neural Core",
                                        color = palette.primary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (memoryEnabled) "$savedMemoryCount saved memories · Live activity" else "Live system activity & memory",
                                        color = palette.secondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.12f))
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Open", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Primary Chat Call-To-Action
                    MirahPrimaryButton(
                        text = "✦  Chat with ${selectedPersona.displayName.substringBefore(' ').replaceFirstChar { it.uppercase() }}",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenChat
                    )

                    // Balanced Glass Quick-Access Grid (No harsh yellow cards, generous readable labels!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDeckTile(
                            title = "Assistants",
                            subtitle = selectedPersona.displayName,
                            accent = palette.accent,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenPersonaPicker
                        )
                        QuickDeckTile(
                            title = "Themes",
                            subtitle = sceneTheme.title,
                            accent = palette.lavender,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenThemePicker
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDeckTile(
                            title = "Voice",
                            subtitle = selectedVoice,
                            accent = palette.cyan,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenVoicePicker
                        )
                        QuickDeckTile(
                            title = "Profile & Apps",
                            subtitle = "Identity & Tools",
                            accent = palette.emerald,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenProfile
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickDeckTile(
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    MirahGlassCard(
        modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = 12.dp,
        elevation = 4.dp,
        accentBorder = accent.copy(alpha = if (palette.isDark) 0.35f else 0.25f),
        onClick = onClick
    ) {
        Text(
            text = title,
            color = palette.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
