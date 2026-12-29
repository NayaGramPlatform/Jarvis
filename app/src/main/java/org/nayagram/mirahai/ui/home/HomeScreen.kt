package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.data.MirahMoodPolicy
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.ui.components.MirahBrandTitle
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahVoiceHeroButton
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Mirah AI Phase 9 Home Screen — Luxury Glassmorphism AI Command Center.
 * Keeps Mirah's portrait face, eyes, and headset fully unobstructed, anchors the
 * voice hero button cleanly in the lower hands/torso zone across screen ratios,
 * and ensures Neural Core, Chat with Mirah, and quick tiles fit without clipping.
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
    selectedPersonaName: String = BrandTypography.APP_DISPLAY_NAME,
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
    reducedMotion: Boolean = false,
    userName: String = "",
    assistantAlias: String = "",
    profileGreeting: String = "",
    waitingForConfirmation: Boolean = false
) {
    val palette = LocalJarvisPalette.current
    val hasPortraitStage = sceneTheme.drawableResOrNull() != null
    val formattedPersonaName = BrandTypography.formatDisplayName(selectedPersonaName)
    val shortPersonaName = BrandTypography.shortFirstName(selectedPersona.displayName)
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
        active = !reducedMotion,
        targetFps = if (isVoiceActive) 45 else 24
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
        waitingForConfirmation -> "Requires confirmation"
        phoneTaskRunning -> "Executing action…"
        liveVoiceState == LiveVoiceState.CONNECTING -> "Connecting voice…"
        effectiveState == OrbState.LISTENING -> "Listening — speak Bangla or English"
        effectiveState == OrbState.THINKING -> "Preparing response…"
        effectiveState == OrbState.SPEAKING -> "Speaking — tap Stop to interrupt"
        effectiveState == OrbState.SUCCESS -> "Completed"
        else -> "Ready to help"
    }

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
            // Soft luminous gradient scrims keeping the character crisp and controls legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to (if (palette.isDark) Color(0x9A081730) else Color(0x6EF5FAFF)),
                                0.16f to Color.Transparent,
                                0.50f to Color.Transparent,
                                0.72f to (if (palette.isDark) Color(0xC20A1D3D) else Color(0xC8F4F9FF)),
                                1.0f to (if (palette.isDark) Color(0xF20A1D3D) else Color(0xF2F4F9FF))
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
            val heroButtonSize = when {
                compactHeight && hasPortraitStage -> 76.dp
                hasPortraitStage -> 86.dp
                compactHeight -> 108.dp
                else -> 136.dp
            }
            // Dynamically reserve generous upper breathing space for Mirah's face/headset/hijab
            // while ensuring the entire lower command deck stays visible above the navigation bar.
            val portraitClearance = when {
                hasPortraitStage -> (maxHeight - 526.dp).coerceIn(if (compactHeight) 82.dp else 128.dp, 268.dp)
                compactHeight -> 22.dp
                else -> 48.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                        contentPadding = 5.dp,
                        onClick = onOpenProfile
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            PersonaAvatarBadge(persona = selectedPersona, size = 36.dp)
                            Column {
                                MirahBrandTitle(
                                    rawName = assistantAlias.ifBlank { formattedPersonaName },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$selectedVoice · ${sceneTheme.title}",
                                    color = palette.secondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MirahIconCircleButton(
                            label = "◎",
                            size = 42.dp,
                            tint = palette.accent,
                            onClick = onOpenNeuralBrain
                        )
                        MirahIconCircleButton(
                            label = "⚙",
                            size = 42.dp,
                            tint = palette.primary,
                            onClick = onOpenSettings
                        )
                    }
                }

                // Clear portrait zone so eyes, face, and headset remain unobstructed
                Spacer(modifier = Modifier.height(portraitClearance))

                // ── Lower-Torso / Hands Voice Core Hero ──
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val greetingText = when {
                        profileGreeting.isNotBlank() -> profileGreeting.trim()
                        userName.isNotBlank() -> "Assalamu Alaikum, ${userName.trim()}."
                        else -> "Assalamu Alaikum! How can I help?"
                    }
                    // Subtle glass backdrop ensures greeting stays readable over bright portraits
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(
                                if (hasPortraitStage) Color(0x880B1D3B) else Color.Transparent
                            )
                            .padding(
                                horizontal = if (hasPortraitStage) 14.dp else 4.dp,
                                vertical = if (hasPortraitStage) 4.dp else 0.dp
                            )
                    ) {
                        Text(
                            text = greetingText,
                            color = if (hasPortraitStage) Color.White else palette.primary,
                            fontSize = if (hasPortraitStage) 15.sp else 21.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Prominent Dimensional Glass Voice Hero Button (positioned over hands/lap area)
                    MirahVoiceHeroButton(
                        orbState = effectiveState,
                        liveVoiceState = liveVoiceState,
                        audioLevel = effectiveAudio,
                        animTime = animTime,
                        reducedMotion = reducedMotion,
                        buttonSize = heroButtonSize,
                        onClick = onOrbTap
                    )

                    // Crisp glass status pill below the mic button for unobstructed face balance
                    Row(
                        modifier = Modifier
                            .shadow(5.dp, RoundedCornerShape(JarvisRadii.pill), ambientColor = statusColor.copy(alpha = 0.2f))
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(palette.glassSurface)
                            .border(1.dp, statusColor.copy(alpha = 0.48f), RoundedCornerShape(JarvisRadii.pill))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusLabel,
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Reserved compact action row so toggling Idle <-> Active does not jump layout
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isVoiceActive,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(JarvisRadii.pill))
                                    .background(if (hasPortraitStage) Color(0x700B1D3B) else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Tap the mic to talk with ${assistantAlias.ifBlank { formattedPersonaName }}",
                                    color = if (hasPortraitStage) Color(0xFFF0F9FF) else palette.secondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = isVoiceActive,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                }

                Spacer(Modifier.height(8.dp))

                // ── Bottom Luxury Glass Command Deck ──
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Neural Core Preview Card
                    MirahGlassCard(
                        contentPadding = 12.dp,
                        elevation = 6.dp,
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
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(palette.accent.copy(alpha = 0.22f), palette.cyan.copy(alpha = 0.28f))
                                            )
                                        )
                                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("◈", color = palette.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(
                                        text = "Neural Core",
                                        color = palette.primary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (memoryEnabled) "$savedMemoryCount saved memories · Live activity" else "Live system activity & memory",
                                        color = palette.secondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Open", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Primary Chat Call-To-Action ("Chat with Mirah")
                    MirahPrimaryButton(
                        text = "✦  Chat with $shortPersonaName",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenChat
                    )

                    // Balanced Glass Quick-Access Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickDeckTile(
                            title = "Assistants",
                            subtitle = BrandTypography.formatDisplayName(selectedPersona.displayName),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(15.dp),
        contentPadding = 10.dp,
        elevation = 4.dp,
        accentBorder = accent.copy(alpha = if (palette.isDark) 0.35f else 0.25f),
        onClick = onClick
    ) {
        Text(
            text = title,
            color = palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
