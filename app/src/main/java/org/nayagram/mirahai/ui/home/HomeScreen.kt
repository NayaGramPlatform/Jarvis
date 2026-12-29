package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import org.nayagram.mirahai.BuildConfig
import org.nayagram.mirahai.R
import org.nayagram.mirahai.data.MirahMoodPolicy
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.ui.components.Jarvis3DButton
import org.nayagram.mirahai.ui.components.Jarvis3DPill
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.ui.components.Jarvis3DStyles
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.orb.JarvisOrb
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisTypography

/**
 * Mirah AI robotic visual HUD home screen:
 * - Full-screen lifecycle-aware animated character stage (4 custom portraits + Minimal HUD)
 * - Left-side vertical robotic module rail linked with animated glowing circuit traces
 * - Unobstructed upper-center portrait showcase so Mirah's face stays clear
 * - Signature 3D Orbital Voice Core (`JarvisOrb`) with iris scanner arcs
 * - Compact Neural Memory card wired directly to the interactive 3D Brain screen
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
    val accent = sceneTheme.accentColor()
    val glassSurface = Color(0xFF0D2D59).copy(alpha = 0.78f)
    val glassBorder = Color(0xFF38BDF8).copy(alpha = 0.50f)
    val textPrimary = Color(0xFFF8FAFC)
    val textSecondary = Color(0xFFBAE6FD)

    var debugVisible by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }
    var wasTaskRunning by remember { mutableStateOf(false) }
    var showSuccessPulse by remember { mutableStateOf(false) }

    val isErrorState = !transientError.isNullOrBlank() || liveVoiceState == LiveVoiceState.ERROR
    androidx.compose.runtime.LaunchedEffect(phoneTaskRunning, isErrorState) {
        if (wasTaskRunning && !phoneTaskRunning && !isErrorState) {
            showSuccessPulse = true
            kotlinx.coroutines.delay(1400L)
            showSuccessPulse = false
        }
        wasTaskRunning = phoneTaskRunning
    }

    val effectiveState = when {
        debugState != null -> debugState!!
        isErrorState -> OrbState.ERROR
        phoneTaskRunning -> OrbState.EXECUTING
        showSuccessPulse -> OrbState.SUCCESS
        else -> orbState
    }
    val isVoiceAudioActive = effectiveState == OrbState.LISTENING || effectiveState == OrbState.SPEAKING
    val effectiveAudio = when {
        debugState != null -> debugAudio
        isVoiceAudioActive -> audioLevel.coerceIn(0f, 1f)
        else -> 0f
    }
    val isSessionActive = liveVoiceState.isSessionActive()

    // Lightweight lifecycle-paused clock strictly for circuit light pulses (28 fps)
    val circuitTime by rememberLifecycleAnimationTime(active = true, targetFps = 28)

    val effectiveMood = MirahMoodPolicy.resolve(
        liveVoiceState = when {
            debugState == OrbState.LISTENING -> LiveVoiceState.LISTENING
            debugState == OrbState.SPEAKING -> LiveVoiceState.SPEAKING
            debugState == OrbState.THINKING -> LiveVoiceState.THINKING
            else -> liveVoiceState
        },
        hasError = isErrorState,
        audioLevel = effectiveAudio
    )

    val stateLabel = when {
        debugState != null -> effectiveState.statusLabel().uppercase()
        isErrorState -> "ERROR"
        phoneTaskRunning -> "EXECUTING"
        showSuccessPulse -> "READY"
        else -> liveVoiceState.name
    }
    val statusColor = when {
        isErrorState -> Color(0xFFFB7185)
        effectiveState == OrbState.LISTENING -> Color(0xFF34D399)
        effectiveState == OrbState.SPEAKING -> Color(0xFF22D3EE)
        effectiveState == OrbState.EXECUTING -> Color(0xFF38BDF8)
        effectiveState == OrbState.SUCCESS -> Color(0xFF10B981)
        effectiveState == OrbState.THINKING -> Color(0xFFFBBF24)
        else -> Color(0xFF38BDF8)
    }
    val statusDetail = when {
        !transientError.isNullOrBlank() -> transientError
        debugState != null -> "preview: ${effectiveState.statusLabel()}"
        phoneTaskRunning -> "Executing requested Android action..."
        showSuccessPulse -> "Action finished — ready for next command"
        liveVoiceState == LiveVoiceState.CONNECTING -> "Establishing secure live voice session..."
        liveVoiceState == LiveVoiceState.LISTENING -> "Listening — speak Bangla, English, or Banglish"
        liveVoiceState == LiveVoiceState.THINKING -> "Processing your request..."
        liveVoiceState == LiveVoiceState.SPEAKING -> "Speaking — tap Stop to interrupt"
        !hasApiKey -> "Chat ready · Add Live Voice key in Settings"
        else -> "Tap the 3D orbital core to start live voice"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Living Character Stage + Ambient Particles + Scanline & Iris Reticle
        MirahCharacterStage(
            sceneTheme = sceneTheme,
            liveVoiceState = when {
                debugState == OrbState.LISTENING -> LiveVoiceState.LISTENING
                debugState == OrbState.SPEAKING -> LiveVoiceState.SPEAKING
                debugState == OrbState.THINKING -> LiveVoiceState.THINKING
                else -> liveVoiceState
            },
            mood = effectiveMood,
            audioLevel = effectiveAudio,
            reducedMotion = reducedMotion,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Jarvis Futuristic HUD Chrome
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Brand Identity + Theme Button + Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onOpenProfile() }
                        .semantics { contentDescription = "Open Profile and AI Skills" }
                        .background(glassSurface)
                        .border(1.dp, glassBorder, RoundedCornerShape(24.dp))
                        .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp)
                ) {
                    PersonaAvatarBadge(
                        persona = selectedPersona,
                        size = 38.dp
                    )
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(
                            text = selectedPersonaName,
                            style = JarvisTypography.titleLight.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            ),
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedVoice.uppercase()} · ${sceneTheme.title.uppercase()}",
                            style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudIconButton(
                        contentDesc = "Open Jarvis Profile",
                        background = glassSurface,
                        borderColor = Color(0xFF22D3EE).copy(alpha = 0.72f),
                        onClick = onOpenProfile
                    ) {
                        Text("P", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF22D3EE))
                    }
                    HudIconButton(
                        contentDesc = "Choose Mirah AI theme",
                        background = glassSurface,
                        borderColor = accent.copy(alpha = 0.65f),
                        onClick = onOpenThemePicker
                    ) {
                        PaletteHudIcon(color = accent)
                    }
                    HudIconButton(
                        contentDesc = "Open settings",
                        background = glassSurface,
                        borderColor = glassBorder,
                        onClick = onOpenSettings
                    ) {
                        GearHudIcon(color = textPrimary)
                    }
                }
            }

            // Middle Hero Band: Slim Left Robotic Module Rail + Circuit Traces | Clear Portrait Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Animated glowing circuit lines flowing from left module rail into the stage
                Canvas(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.55f)
                        .height(178.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val startX = 64f
                    val nodeYs = listOf(h * 0.14f, h * 0.38f, h * 0.62f, h * 0.86f)
                    val nodeColors = listOf(
                        Color(0xFF22D3EE),
                        Color(0xFF10B981),
                        Color(0xFFFBBF24),
                        Color(0xFFA855F7)
                    )
                    val targetX = w * 0.88f
                    val targetY = h * 0.44f

                    nodeYs.forEachIndexed { idx, ny ->
                        val c = nodeColors[idx]
                        val midX = startX + (targetX - startX) * (0.42f + (idx % 2) * 0.14f)
                        val path = Path().apply {
                            moveTo(startX, ny)
                            lineTo(midX, ny)
                            lineTo(targetX, targetY)
                        }
                        drawPath(
                            path = path,
                            color = c.copy(alpha = 0.24f),
                            style = Stroke(width = 1.6f, cap = StrokeCap.Round)
                        )
                        // Travelling pulse spark along the circuit line
                        val t = ((circuitTime * 0.45f + idx * 0.24f) % 1f)
                        val px: Float
                        val py: Float
                        if (t < 0.5f) {
                            val local = t * 2f
                            px = startX + (midX - startX) * local
                            py = ny
                        } else {
                            val local = (t - 0.5f) * 2f
                            px = midX + (targetX - midX) * local
                            py = ny + (targetY - ny) * local
                        }
                        drawCircle(color = c.copy(alpha = 0.48f), radius = 5.0f, center = Offset(px, py))
                        drawCircle(color = Color.White, radius = 1.8f, center = Offset(px, py))
                    }
                    // Tiny target anchor dot
                    drawCircle(color = accent.copy(alpha = 0.42f), radius = 6.5f, center = Offset(targetX, targetY))
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 2.0f, center = Offset(targetX, targetY))
                }

                // Slim vertical left module pills (leaves center/upper portrait completely open!)
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(86.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircuitModuleChip(
                        code = "M",
                        label = "MEMORY",
                        accent = Color(0xFF22D3EE),
                        onClick = onOpenNeuralBrain
                    )
                    CircuitModuleChip(
                        code = "V",
                        label = "VOICE",
                        accent = Color(0xFF10B981),
                        onClick = onOpenVoicePicker
                    )
                    CircuitModuleChip(
                        code = "T",
                        label = "THEME",
                        accent = Color(0xFFFBBF24),
                        onClick = onOpenThemePicker
                    )
                    CircuitModuleChip(
                        code = "A",
                        label = "APPS",
                        accent = Color(0xFFA855F7),
                        onClick = onOpenIntegrations
                    )
                }
            }

            // Status & Mood Telemetry Pill + Live Signal Bars
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF041022).copy(alpha = 0.82f))
                        .border(1.dp, statusColor.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                            onLongClick = { if (BuildConfig.DEBUG) debugVisible = !debugVisible }
                        )
                        .padding(horizontal = 13.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = stateLabel,
                        style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.4.sp),
                        color = statusColor
                    )
                    val secondaryTag = if (effectiveMood.label.equals(stateLabel, ignoreCase = true)) {
                        when (liveVoiceState) {
                            LiveVoiceState.LISTENING -> "MIC ACTIVE"
                            LiveVoiceState.SPEAKING -> "LIVE VOICE"
                            LiveVoiceState.THINKING -> "PROCESSING"
                            else -> "READY"
                        }
                    } else {
                        effectiveMood.label
                    }
                    Text(
                        text = "· $secondaryTag",
                        style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.9.sp),
                        color = textSecondary.copy(alpha = 0.92f)
                    )
                }

                // Compact live telemetry bar indicator
                AudioWaveformStrip(
                    level = if (isVoiceAudioActive) effectiveAudio else 0f,
                    active = isVoiceAudioActive,
                    color = statusColor,
                    accent = accent
                )
            }

            Spacer(Modifier.height(2.dp))

            // Signature 3D Orbital Action Button (compact over portrait, grand in Minimal HUD)
            val orbSize = if (sceneTheme.isPortraitScene) 118.dp else 192.dp
            JarvisOrb(
                orbState = effectiveState,
                audioLevel = effectiveAudio,
                isError = isErrorState,
                pulseEnabled = pulseEnabled && !reducedMotion,
                size = orbSize,
                onClick = onOrbTap
            )

            Text(
                text = statusDetail,
                style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = if (isErrorState) Color(0xFFFCA5A5) else textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            AnimatedVisibility(
                visible = liveVoiceState == LiveVoiceState.SPEAKING || isSessionActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (liveVoiceState == LiveVoiceState.SPEAKING) {
                        Jarvis3DPill(
                            text = "Stop speaking",
                            style = Jarvis3DStyles.NavyGlass,
                            onClick = onStopSpeaking,
                            fontSize = 12.sp,
                            modifier = Modifier.width(136.dp)
                        )
                    }
                    Jarvis3DPill(
                        text = "End session",
                        style = Jarvis3DStyles.CrimsonStop,
                        onClick = onOrbTap,
                        fontSize = 12.sp,
                        modifier = Modifier.width(128.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Holographic Neural Memory 3D Brain Card (inspired by reference video)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0F315F).copy(alpha = 0.86f))
                    .border(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.52f), RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenNeuralBrain
                    )
                    .semantics { contentDescription = "Open 3D Neural Memory Brain" }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Neural memory",
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = if (memoryEnabled) {
                            "$savedMemoryCount saved · explore in 3D brain"
                        } else {
                            "Opt-in local memory · open 3D brain"
                        },
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                Jarvis3DPill(
                    text = "3D Brain",
                    style = Jarvis3DStyles.NeuralPurple,
                    onClick = onOpenNeuralBrain,
                    fontSize = 12.sp,
                    modifier = Modifier.width(102.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Primary Tactile 3D Robotic Command Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Jarvis3DButton(
                    text = "Assistants",
                    subtitle = selectedPersonaName.substringBefore(" "),
                    style = Jarvis3DStyles.NavyGlass,
                    onClick = onOpenPersonaPicker,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(0.88f)
                )
                Jarvis3DButton(
                    text = "✦ Chat with Mirah",
                    subtitle = "Text · Images · Files",
                    style = Jarvis3DStyles.CyanPrimary,
                    onClick = onOpenChat,
                    fontSize = 13.sp,
                    accessibilityLabel = "Open Mirah AI chat",
                    modifier = Modifier.weight(1.42f)
                )
                Jarvis3DButton(
                    text = "Themes",
                    subtitle = "Theme ${sceneTheme.indexLabel}",
                    style = Jarvis3DStyles.AmberAccent,
                    onClick = onOpenThemePicker,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(0.78f)
                )
            }

            if (BuildConfig.DEBUG && debugVisible) {
                Spacer(Modifier.height(6.dp))
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OrbState.entries.forEach { stateOption ->
                            val selected = effectiveState == stateOption
                            Text(
                                stateOption.statusLabel(),
                                style = JarvisTypography.statusMono.copy(fontSize = 9.sp),
                                color = if (selected) accent else textSecondary,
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
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color(0xFF1E3A5F)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (pulseEnabled) "pulse:on" else "pulse:off",
                            style = JarvisTypography.statusMono.copy(fontSize = 9.sp),
                            color = Color(0xFF10B981),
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
private fun CircuitModuleChip(
    code: String,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF041226).copy(alpha = 0.80f))
            .border(1.dp, accent.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f))
                .border(1.dp, accent.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = code,
                style = JarvisTypography.statusMono.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
        Text(
            text = label,
            style = JarvisTypography.statusMono.copy(fontSize = 7.sp, letterSpacing = 0.5.sp),
            color = Color(0xFFE0F2FE),
            maxLines = 1
        )
    }
}

@Composable
private fun HudIconButton(
    contentDesc: String,
    background: Color,
    borderColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PaletteHudIcon(color: Color) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.40f
        drawCircle(color = color, radius = r, center = Offset(cx, cy), style = Stroke(width = 1.9f))
        drawCircle(color = color, radius = 2.0f, center = Offset(cx - 3.4f, cy - 2.4f))
        drawCircle(color = Color(0xFFFBBF24), radius = 2.0f, center = Offset(cx + 3.0f, cy - 2.6f))
        drawCircle(color = Color(0xFF10B981), radius = 2.0f, center = Offset(cx - 3.2f, cy + 3.0f))
        drawCircle(color = Color(0xFFE0F2FE), radius = 2.0f, center = Offset(cx + 2.8f, cy + 2.4f))
    }
}

@Composable
private fun GearHudIcon(color: Color) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val innerR = size.minDimension * 0.16f
        val ringR = size.minDimension * 0.30f
        val toothOuter = size.minDimension * 0.44f
        drawCircle(color = color, radius = ringR, center = Offset(cx, cy), style = Stroke(width = 2.0f))
        drawCircle(color = color, radius = innerR, center = Offset(cx, cy), style = Stroke(width = 1.5f))
        for (i in 0 until 8) {
            val rad = (i * 45.0) * (Math.PI / 180.0)
            drawLine(
                color = color,
                start = Offset(cx + cos(rad).toFloat() * ringR, cy + sin(rad).toFloat() * ringR),
                end = Offset(cx + cos(rad).toFloat() * toothOuter, cy + sin(rad).toFloat() * toothOuter),
                strokeWidth = 2.3f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    accent: Color,
    background: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = Color(0xFFEFF6FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 0.5.sp),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Driven strictly by real microphone or speech audio amplitude.
 * Shows flat minimal indicators when idle so the HUD never implies fake voice activity.
 */
@Composable
private fun AudioWaveformStrip(
    level: Float,
    active: Boolean,
    color: Color,
    accent: Color
) {
    val weights = remember { listOf(0.42f, 0.72f, 1.0f, 0.65f, 0.90f, 0.48f) }
    val clamped = if (active) level.coerceIn(0f, 1f) else 0f
    Row(
        modifier = Modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        weights.forEachIndexed { index, weight ->
            val barHeight = if (active) (3f + 13f * clamped * weight).dp else 3.dp
            Box(
                modifier = Modifier
                    .width(2.8.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        (if (index % 2 == 0) color else accent)
                            .copy(alpha = if (active) 0.95f else 0.40f)
                    )
            )
        }
    }
}
