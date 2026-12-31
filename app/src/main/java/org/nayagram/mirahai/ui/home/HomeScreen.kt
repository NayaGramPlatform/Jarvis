package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import org.nayagram.mirahai.ui.components.MirahVoiceHeroButton
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import org.nayagram.mirahai.voice.VoiceSessionManager
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mirah AI Phase 13 Home Screen — Refined Luxury Glass Command Center.
 *
 * Layout directly follows the user's annotated reference:
 * - Top bar: crisp "Mirah AI" glass pill + refined vector Neural Core & Settings buttons.
 * - Center: fully unobstructed character stage (voice button moved down to bottom dock).
 * - Blue-box slot: real-time AI/User subtitle & active speaker stage during voice activity,
 *   or sleek Neural Core strip when idle.
 * - Bottom 3-control dock: Chat (left) · Voice/Mic hero (center) · Camera Vision (right),
 *   neatly positioned with zero clipping above the Android navigation bar.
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
    sceneTheme: MirahSceneTheme = MirahSceneTheme.CITY_NIGHT,
    savedMemoryCount: Int = 0,
    memoryEnabled: Boolean = true,
    onStopSpeaking: () -> Unit = {},
    onOpenVoicePicker: () -> Unit = {},
    onOpenPersonaPicker: () -> Unit = {},
    onOpenIntegrations: () -> Unit = {},
    onOpenThemePicker: () -> Unit = {},
    onOpenNeuralBrain: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenCamera: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    selectedPersona: AssistantPersona = AssistantPersona.MIRAH,
    reducedMotion: Boolean = false,
    userName: String = "",
    assistantAlias: String = "",
    profileGreeting: String = "",
    waitingForConfirmation: Boolean = false,
    subtitleState: VoiceSessionManager.VoiceSubtitleState = VoiceSessionManager.VoiceSubtitleState()
) {
    val palette = LocalJarvisPalette.current
    val hasPortraitStage = sceneTheme.isPortraitScene
    val formattedPersonaName = BrandTypography.formatDisplayName(selectedPersonaName)
    val shortPersonaName = BrandTypography.shortFirstName(selectedPersona.displayName)

    var wasTaskRunning by remember { mutableStateOf(false) }
    var showSuccessPulse by remember { mutableStateOf(false) }
    val isErrorState = !transientError.isNullOrBlank() ||
        liveVoiceState == LiveVoiceState.ERROR ||
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.FAILED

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

    val showSubtitleStage = isVoiceActive ||
        isErrorState ||
        phoneTaskRunning ||
        waitingForConfirmation ||
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.RECOVERING ||
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.INTERRUPTED

    val effectiveAudio = if (effectiveState == OrbState.LISTENING || effectiveState == OrbState.SPEAKING) {
        audioLevel.coerceIn(0f, 1f)
    } else 0f

    val animTime by rememberLifecycleAnimationTime(
        active = !reducedMotion && (isVoiceActive || showSubtitleStage),
        targetFps = if (isVoiceActive) 45 else 24
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            isErrorState -> palette.error
            phoneTaskRunning -> Color(0xFFF59E0B)
            effectiveState == OrbState.LISTENING || effectiveState == OrbState.SUCCESS -> palette.emerald
            effectiveState == OrbState.SPEAKING -> palette.cyan
            else -> palette.accent
        },
        animationSpec = tween(220),
        label = "homeStatusColor"
    )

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
            // Airy translucent edge scrims — keeps Mirah completely visible & vibrant
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to (if (palette.isDark) Color(0x52081730) else Color(0x38F5FAFF)),
                                0.12f to Color.Transparent,
                                0.65f to Color.Transparent,
                                0.80f to (if (palette.isDark) Color(0x900A1D3D) else Color(0x94F4F9FF)),
                                1.0f to (if (palette.isDark) Color(0xE80A1D3D) else Color(0xECF4F9FF))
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
            val heroButtonSize = if (compactHeight) 66.dp else 76.dp
            val sideDockSize = if (compactHeight) 50.dp else 56.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ── Top Navigation Bar (Refined glass pill + crisp vector icons) ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MirahGlassCard(
                        shape = RoundedCornerShape(JarvisRadii.pill),
                        elevation = 6.dp,
                        contentPadding = 4.dp,
                        accentBorder = palette.cyan.copy(alpha = if (palette.isDark) 0.55f else 0.42f),
                        onClick = onOpenProfile
                    ) {
                        Row(
                            modifier = Modifier.padding(end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            PersonaAvatarBadge(persona = selectedPersona, size = 34.dp)
                            MirahBrandTitle(
                                rawName = assistantAlias.ifBlank { formattedPersonaName },
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RefinedTopIconButton(
                            contentDescription = "AI Browser",
                            borderTint = palette.cyan.copy(alpha = 0.55f),
                            onClick = onOpenBrowser
                        ) {
                            BrowserGlobeVectorIcon(color = palette.cyan, size = 20.dp)
                        }
                        RefinedTopIconButton(
                            contentDescription = "Neural Core",
                            borderTint = palette.cyan.copy(alpha = 0.48f),
                            onClick = onOpenNeuralBrain
                        ) {
                            NeuralCoreVectorIcon(color = palette.accent, size = 20.dp)
                        }
                        RefinedTopIconButton(
                            contentDescription = "Settings",
                            borderTint = palette.primary.copy(alpha = 0.22f),
                            onClick = onOpenSettings
                        ) {
                            SettingsGearVectorIcon(color = palette.primary, size = 20.dp)
                        }
                    }
                }

                // ── Full Unobstructed Character Window ──
                Spacer(modifier = Modifier.weight(1f))

                // ── Lower Stage: Greeting + Live Subtitle Card + Balanced 3-Control Dock ──
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (compactHeight) 4.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val greetingText = when {
                        profileGreeting.isNotBlank() -> profileGreeting.trim()
                        userName.isNotBlank() -> "Assalamu Alaikum, ${userName.trim()}."
                        else -> "Assalamu Alaikum! How can I help?"
                    }
                    Text(
                        text = greetingText,
                        color = if (hasPortraitStage) Color.White else palette.primary,
                        fontSize = if (compactHeight) 17.sp else 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = if (hasPortraitStage) Shadow(
                                color = Color(0xCC06142B),
                                offset = Offset(0f, 2f),
                                blurRadius = 10f
                            ) else null
                        )
                    )

                    // ── Blue-Rectangle Zone: Live Subtitles & Active Speaker / Compact Neural Core ──
                    AnimatedContent(
                        targetState = showSubtitleStage,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                        label = "blueSlotStage"
                    ) { active ->
                        if (active) {
                            LiveSubtitleStageCard(
                                shortPersonaName = shortPersonaName,
                                selectedPersona = selectedPersona,
                                effectiveState = effectiveState,
                                liveVoiceState = liveVoiceState,
                                subtitleState = subtitleState,
                                transientError = transientError,
                                hasApiKey = hasApiKey,
                                waitingForConfirmation = waitingForConfirmation,
                                phoneTaskRunning = phoneTaskRunning,
                                statusColor = statusColor,
                                audioLevel = effectiveAudio,
                                animTime = animTime,
                                reducedMotion = reducedMotion,
                                onStopSpeaking = onStopSpeaking,
                                onEndSession = onOrbTap
                            )
                        } else {
                            MirahGlassCard(
                                contentPadding = 11.dp,
                                elevation = 8.dp,
                                shape = RoundedCornerShape(20.dp),
                                accentBorder = palette.cyan.copy(alpha = if (palette.isDark) 0.45f else 0.36f),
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
                                                        listOf(
                                                            palette.accent.copy(alpha = 0.22f),
                                                            palette.cyan.copy(alpha = 0.28f)
                                                        )
                                                    )
                                                )
                                                .border(
                                                    1.dp,
                                                    palette.cyan.copy(alpha = 0.45f),
                                                    RoundedCornerShape(12.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            NeuralCoreVectorIcon(color = palette.accent, size = 20.dp)
                                        }
                                        Column {
                                            Text(
                                                text = "Neural Core",
                                                color = palette.primary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = when {
                                                    !hasApiKey -> "Tap Settings to configure AI"
                                                    memoryEnabled -> "$savedMemoryCount saved memories · Ready"
                                                    else -> "Live activity & memory"
                                                },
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
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.13f))
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            "Open",
                                            color = palette.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Bottom Balanced 3-Control Dock: Chat (Left) · Voice (Center) · Camera (Right) ──
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DockSideButton(
                            label = "Chat",
                            size = sideDockSize,
                            accent = palette.accent,
                            onClick = onOpenChat
                        ) {
                            ChatBubbleVectorIcon(color = palette.accent, size = 23.dp)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            MirahVoiceHeroButton(
                                orbState = effectiveState,
                                liveVoiceState = liveVoiceState,
                                audioLevel = effectiveAudio,
                                animTime = animTime,
                                reducedMotion = reducedMotion,
                                buttonSize = heroButtonSize,
                                onClick = onOrbTap
                            )
                            Text(
                                text = when {
                                    effectiveState == OrbState.SPEAKING -> "Tap to end"
                                    effectiveState == OrbState.LISTENING -> "Listening"
                                    liveVoiceState == LiveVoiceState.CONNECTING -> "Connecting"
                                    else -> "Voice"
                                },
                                color = if (palette.isDark) Color(0xFFE2E8F0) else Color(0xFF0F172A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        DockSideButton(
                            label = "Camera",
                            size = sideDockSize,
                            accent = palette.emerald,
                            onClick = onOpenCamera
                        ) {
                            CameraVectorIcon(color = palette.emerald, size = 23.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSubtitleStageCard(
    shortPersonaName: String,
    selectedPersona: AssistantPersona,
    effectiveState: OrbState,
    liveVoiceState: LiveVoiceState,
    subtitleState: VoiceSessionManager.VoiceSubtitleState,
    transientError: String?,
    hasApiKey: Boolean,
    waitingForConfirmation: Boolean,
    phoneTaskRunning: Boolean,
    statusColor: Color,
    audioLevel: Float,
    animTime: Float,
    reducedMotion: Boolean,
    onStopSpeaking: () -> Unit,
    onEndSession: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val isUserSpeaker = subtitleState.activeSpeaker == VoiceSessionManager.ActiveSpeaker.USER ||
        effectiveState == OrbState.LISTENING
    val isAssistantSpeaker = subtitleState.activeSpeaker == VoiceSessionManager.ActiveSpeaker.ASSISTANT ||
        effectiveState == OrbState.SPEAKING

    val speakerAccent = when {
        !transientError.isNullOrBlank() ||
            subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.FAILED -> Color(0xFFDC2626)
        phoneTaskRunning -> Color(0xFFF59E0B)
        isUserSpeaker -> Color(0xFF10B981)
        isAssistantSpeaker -> Color(0xFF06B6D4)
        else -> statusColor
    }

    val speakerTitle = when {
        !transientError.isNullOrBlank() -> "Notice"
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.FAILED -> "Voice paused"
        waitingForConfirmation -> "Confirmation needed"
        phoneTaskRunning -> "$shortPersonaName · Running action"
        liveVoiceState == LiveVoiceState.CONNECTING ||
            subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.RECOVERING -> "Connecting…"
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.INTERRUPTED -> "Paused — listening"
        isAssistantSpeaker -> "$shortPersonaName · Speaking"
        isUserSpeaker -> "You · Listening"
        effectiveState == OrbState.THINKING -> "$shortPersonaName · Thinking"
        !hasApiKey -> "Setup required"
        else -> shortPersonaName
    }

    val subtitleBody = when {
        !transientError.isNullOrBlank() -> transientError.replaceFirstChar { it.uppercase() }
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.FAILED ->
            subtitleState.errorReason.ifBlank { "Voice connection interrupted. Tap Voice to retry." }
        !hasApiKey -> "Open Settings to add your Gemini API key."
        waitingForConfirmation -> "Confirm the action shown on screen to continue."
        isAssistantSpeaker && subtitleState.assistantText.isNotBlank() -> subtitleState.assistantText
        isUserSpeaker && subtitleState.userText.isNotBlank() -> subtitleState.userText
        subtitleState.diagnosticState == VoiceSessionManager.VoiceDiagnosticState.RECOVERING ->
            subtitleState.errorReason.ifBlank { "Reconnecting voice session…" }
        effectiveState == OrbState.LISTENING -> "Speak naturally in বাংলা or English…"
        effectiveState == OrbState.THINKING -> "Preparing your response…"
        effectiveState == OrbState.SPEAKING -> "Responding…"
        else -> "Ready to help."
    }

    MirahGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp),
        shape = RoundedCornerShape(20.dp),
        contentPadding = 12.dp,
        elevation = 8.dp,
        accentBorder = speakerAccent.copy(alpha = 0.62f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isAssistantSpeaker) {
                        PersonaAvatarBadge(persona = selectedPersona, size = 22.dp)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(speakerAccent)
                        )
                    }
                    Text(
                        text = speakerTitle,
                        color = speakerAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isUserSpeaker || isAssistantSpeaker) {
                        MiniVoiceBars(
                            color = speakerAccent,
                            audioLevel = audioLevel,
                            animTime = animTime,
                            reducedMotion = reducedMotion
                        )
                    }
                }
                if (effectiveState == OrbState.SPEAKING) {
                    Text(
                        text = "Stop",
                        color = Color(0xFFDC2626),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0x1ADC2626))
                            .clickable(role = Role.Button, onClick = onStopSpeaking)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                } else if (liveVoiceState.isSessionActive() || liveVoiceState == LiveVoiceState.CONNECTING) {
                    Text(
                        text = "End",
                        color = Color(0xFFDC2626),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0x1ADC2626))
                            .clickable(role = Role.Button, onClick = onEndSession)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = subtitleBody,
                color = palette.primary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniVoiceBars(
    color: Color,
    audioLevel: Float,
    animTime: Float,
    reducedMotion: Boolean
) {
    Canvas(modifier = Modifier.size(width = 24.dp, height = 14.dp)) {
        val barW = 2.6.dp.toPx()
        val gap = (size.width - barW * 4f) / 3f
        val safe = audioLevel.coerceIn(0.18f, 1f)
        for (i in 0 until 4) {
            val wave = if (reducedMotion) 0.55f else 0.4f + 0.6f * kotlin.math.abs(sin(animTime * 6f + i * 1.1f))
            val h = (size.height * (0.28f + 0.72f * safe * wave)).coerceIn(3.dp.toPx(), size.height)
            val x = i * (barW + gap)
            val y = (size.height - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
private fun RefinedTopIconButton(
    contentDescription: String,
    borderTint: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = Modifier
            .size(42.dp)
            .shadow(6.dp, CircleShape, ambientColor = palette.accent.copy(alpha = 0.22f))
            .clip(CircleShape)
            .background(if (palette.isDark) Color(0xCC0F1F3A) else Color(0xEBFFFFFF))
            .border(1.2.dp, borderTint, CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun DockSideButton(
    label: String,
    size: Dp,
    accent: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .shadow(8.dp, CircleShape, ambientColor = accent.copy(alpha = 0.30f))
                .clip(CircleShape)
                .background(if (palette.isDark) Color(0xD80F1F3A) else Color(0xF2FFFFFF))
                .border(1.5.dp, accent.copy(alpha = 0.55f), CircleShape)
                .semantics { contentDescription = label }
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Text(
            text = label,
            color = if (palette.isDark) Color(0xFFE2E8F0) else Color(0xFF0F172A),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun BrowserGlobeVectorIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = this.size.minDimension * 0.40f
        val stroke = 1.8.dp.toPx()
        drawCircle(color = color, radius = r, center = Offset(cx, cy), style = Stroke(stroke))
        drawLine(
            color = color.copy(alpha = 0.85f),
            start = Offset(cx - r, cy),
            end = Offset(cx + r, cy),
            strokeWidth = stroke * 0.85f
        )
        drawOval(
            color = color.copy(alpha = 0.85f),
            topLeft = Offset(cx - r * 0.46f, cy - r),
            size = androidx.compose.ui.geometry.Size(r * 0.92f, r * 2f),
            style = Stroke(stroke * 0.85f)
        )
    }
}

@Composable
private fun NeuralCoreVectorIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val stroke = 1.9.dp.toPx()
        drawCircle(color = color, radius = this.size.minDimension * 0.40f, center = Offset(cx, cy), style = Stroke(stroke))
        drawCircle(color = color.copy(alpha = 0.72f), radius = this.size.minDimension * 0.22f, center = Offset(cx, cy), style = Stroke(stroke * 0.85f))
        drawCircle(color = color, radius = this.size.minDimension * 0.09f, center = Offset(cx, cy))
    }
}

@Composable
private fun SettingsGearVectorIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val rInner = this.size.minDimension * 0.27f
        val rOuter = this.size.minDimension * 0.42f
        val stroke = 1.9.dp.toPx()
        for (i in 0 until 8) {
            val angle = i * (Math.PI / 4.0)
            val sx = cx + (cos(angle) * rInner * 1.15f).toFloat()
            val sy = cy + (sin(angle) * rInner * 1.15f).toFloat()
            val ex = cx + (cos(angle) * rOuter).toFloat()
            val ey = cy + (sin(angle) * rOuter).toFloat()
            drawLine(color = color, start = Offset(sx, sy), end = Offset(ex, ey), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        drawCircle(color = color, radius = rInner, center = Offset(cx, cy), style = Stroke(stroke))
        drawCircle(color = color, radius = this.size.minDimension * 0.11f, center = Offset(cx, cy), style = Stroke(stroke * 0.85f))
    }
}

@Composable
private fun ChatBubbleVectorIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 2.0.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.22f)
            lineTo(w * 0.82f, h * 0.22f)
            quadraticTo(w * 0.90f, h * 0.22f, w * 0.90f, h * 0.32f)
            lineTo(w * 0.90f, h * 0.62f)
            quadraticTo(w * 0.90f, h * 0.72f, w * 0.80f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.22f, h * 0.86f)
            lineTo(w * 0.24f, h * 0.72f)
            lineTo(w * 0.18f, h * 0.72f)
            quadraticTo(w * 0.10f, h * 0.72f, w * 0.10f, h * 0.62f)
            lineTo(w * 0.10f, h * 0.32f)
            quadraticTo(w * 0.10f, h * 0.22f, w * 0.18f, h * 0.22f)
            close()
        }
        drawPath(path, color = color, style = Stroke(stroke, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.28f, h * 0.41f), Offset(w * 0.72f, h * 0.41f), stroke * 0.9f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.28f, h * 0.55f), Offset(w * 0.58f, h * 0.55f), stroke * 0.9f, StrokeCap.Round)
    }
}

@Composable
private fun CameraVectorIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 2.0.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.12f, h * 0.34f)
            lineTo(w * 0.30f, h * 0.34f)
            lineTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.64f, h * 0.22f)
            lineTo(w * 0.70f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.34f)
            quadraticTo(w * 0.92f, h * 0.34f, w * 0.92f, h * 0.42f)
            lineTo(w * 0.92f, h * 0.76f)
            quadraticTo(w * 0.92f, h * 0.84f, w * 0.84f, h * 0.84f)
            lineTo(w * 0.16f, h * 0.84f)
            quadraticTo(w * 0.08f, h * 0.84f, w * 0.08f, h * 0.76f)
            lineTo(w * 0.08f, h * 0.42f)
            quadraticTo(w * 0.08f, h * 0.34f, w * 0.12f, h * 0.34f)
            close()
        }
        drawPath(body, color = color, style = Stroke(stroke, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawCircle(color = color, radius = this.size.minDimension * 0.17f, center = Offset(w * 0.50f, h * 0.58f), style = Stroke(stroke))
        drawCircle(color = color, radius = this.size.minDimension * 0.045f, center = Offset(w * 0.77f, h * 0.45f))
    }
}
