package org.nayagram.mirahai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Large, dimensional luxury glass voice hero button placed prominently in front
 * of the AI character / Neural Core.
 *
 * All waveform & ripple motion is driven strictly by real microphone RMS
 * (during LISTENING) or real outgoing PCM playback RMS (during SPEAKING).
 * Zero fake random bouncing when audioLevel is 0.
 */
@Composable
fun MirahVoiceHeroButton(
    orbState: OrbState,
    liveVoiceState: LiveVoiceState,
    audioLevel: Float,
    animTime: Float,
    reducedMotion: Boolean = false,
    buttonSize: Dp = 104.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, tween(110), label = "voiceHeroScale")

    val safeAudio = audioLevel.coerceIn(0f, 1f)
    val isListening = orbState == OrbState.LISTENING
    val isSpeaking = orbState == OrbState.SPEAKING
    val isThinking = orbState == OrbState.THINKING || liveVoiceState == LiveVoiceState.CONNECTING
    val isExecuting = orbState == OrbState.EXECUTING
    val isError = orbState == OrbState.ERROR
    val isSuccess = orbState == OrbState.SUCCESS
    val isAudioActive = isListening || isSpeaking

    val primaryGlow by animateColorAsState(
        targetValue = when {
            isError -> palette.error
            isExecuting -> Color(0xFFF59E0B)
            isListening || isSuccess -> palette.emerald
            isSpeaking -> palette.cyan
            isThinking -> palette.lavender
            else -> palette.accent
        },
        animationSpec = tween(220),
        label = "voiceHeroPrimaryGlow"
    )
    val secondaryGlow by animateColorAsState(
        targetValue = when {
            isError -> Color(0xFFF43F5E)
            isExecuting -> palette.cyan
            isListening -> palette.cyan
            isSpeaking -> palette.emerald
            else -> palette.cyan
        },
        animationSpec = tween(220),
        label = "voiceHeroSecondaryGlow"
    )

    val outerSize = buttonSize + 36.dp
    val haloCanvasSize = buttonSize + 88.dp
    val actionDesc = when {
        isError -> "Retry voice assistant"
        isSpeaking -> "Interrupt or end voice session"
        isListening -> "Stop listening"
        isThinking -> "Connecting or thinking, tap to cancel"
        else -> "Start live voice with Mirah AI"
    }

    Box(
        modifier = modifier
            .size(outerSize)
            .semantics {
                role = Role.Button
                contentDescription = actionDesc
            },
        contentAlignment = Alignment.Center
    ) {
        // Real-time audio-reactive ring, sonar waves, radial waveform & progress arcs
        Canvas(modifier = Modifier.requiredSize(haloCanvasSize)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val btnR = buttonSize.toPx() / 2f
            val breath = if (reducedMotion) 1f else 1f + sin(animTime * 1.5f) * 0.032f

            // Soft ambient halo glow
            val haloScale = if (isAudioActive) 1.52f + safeAudio * 0.36f else 1.44f * breath
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = if (isAudioActive) 0.34f + safeAudio * 0.20f else if (palette.isDark) 0.28f else 0.22f),
                        secondaryGlow.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = btnR * haloScale
                ),
                radius = btnR * haloScale,
                center = Offset(cx, cy)
            )

            // Steady calm ring for Error (no aggressive flashing)
            if (isError) {
                drawCircle(
                    color = palette.error.copy(alpha = 0.55f),
                    radius = btnR + 14.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx())
                )
            } else if (isThinking && !reducedMotion) {
                // Orbiting neural processing double arcs
                val r = btnR + 16.dp.toPx()
                val angle = (animTime * 120f) % 360f
                drawArc(
                    color = palette.accent.copy(alpha = 0.85f),
                    startAngle = angle,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = palette.cyan.copy(alpha = 0.78f),
                    startAngle = (angle + 180f) % 360f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )
            } else if (isExecuting && !reducedMotion) {
                // Crisp action-execution sweeping progress ring
                val r = btnR + 15.dp.toPx()
                val angle = (animTime * 180f) % 360f
                drawCircle(
                    color = Color(0xFFF59E0B).copy(alpha = 0.24f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color(0xFFF59E0B), palette.cyan, Color(0xFFF59E0B))),
                    startAngle = angle,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                )
            } else {
                // Idle subtle glass light ring
                drawCircle(
                    color = primaryGlow.copy(alpha = if (palette.isDark) 0.36f else 0.28f),
                    radius = btnR + 12.dp.toPx() * breath,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Real audio-driven expanding circular sound waves & 24-bar radial waveform
            if (isAudioActive) {
                if (!reducedMotion && safeAudio > 0.03f) {
                    val phase = (animTime * 1.15f) % 1f
                    val waveR = btnR + (10.dp.toPx() + phase * 32.dp.toPx()) * (0.65f + safeAudio * 0.65f)
                    val waveAlpha = ((1f - phase) * (0.28f + safeAudio * 0.42f)).coerceIn(0f, 0.70f)
                    drawCircle(
                        color = primaryGlow.copy(alpha = waveAlpha),
                        radius = waveR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                }

                val barCount = 24
                val innerR = btnR + 10.dp.toPx()
                for (i in 0 until barCount) {
                    val angle = (i.toFloat() / barCount) * 2f * PI.toFloat() - (PI.toFloat() / 2f)
                    // Modulate gently around the ring strictly scaled by REAL safeAudio RMS (0 when silent!)
                    val harmonic = 0.55f + 0.45f * sin(i * 1.1f + (if (reducedMotion) 0f else animTime * 6.5f))
                    val barLen = (3.dp.toPx() + safeAudio * 26.dp.toPx() * harmonic)
                    val sx = cx + cos(angle) * innerR
                    val sy = cy + sin(angle) * innerR
                    val ex = cx + cos(angle) * (innerR + barLen)
                    val ey = cy + sin(angle) * (innerR + barLen)
                    val barColor = if (i % 2 == 0) primaryGlow else secondaryGlow
                    drawLine(
                        color = barColor.copy(alpha = 0.38f + safeAudio * 0.60f),
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Dimensional Glass-Inspired Core Hero Button (Royal Blue -> Neon Cyan -> Emerald)
        Box(
            modifier = Modifier
                .scale(scale)
                .size(buttonSize)
                .shadow(
                    elevation = if (isAudioActive) 22.dp else 14.dp,
                    shape = CircleShape,
                    ambientColor = primaryGlow.copy(alpha = 0.52f),
                    spotColor = secondaryGlow.copy(alpha = 0.52f)
                )
                .clip(CircleShape)
                .background(
                    when {
                        isError -> Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFFF43F5E)))
                        isExecuting -> Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFF06B6D4)))
                        isListening -> Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF06B6D4), Color(0xFF2563EB)))
                        isSpeaking -> Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF10B981), Color(0xFF2563EB)))
                        else -> Brush.linearGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9), Color(0xFF10B981)))
                    }
                )
                .border(
                    width = 2.4.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.20f))
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            // Subtle upper specular glass reflection
            Canvas(modifier = Modifier.size(buttonSize)) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(w * 0.34f, h * 0.26f),
                        radius = w * 0.52f
                    ),
                    radius = w * 0.52f,
                    center = Offset(w * 0.34f, h * 0.26f)
                )

                // Crisp vector icon inside hero button (Mic / Waveform / Stop / Thinking dots)
                val cx = w / 2f
                val cy = h / 2f
                val strokeW = w * 0.068f
                when {
                    isListening -> {
                        // Crisp microphone icon
                        val capW = w * 0.20f
                        val capH = h * 0.30f
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - capW / 2f, cy - capH * 0.72f),
                            size = Size(capW, capH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(capW / 2f, capW / 2f)
                        )
                        val cradle = Path().apply {
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(
                                    cx - w * 0.20f, cy - h * 0.14f,
                                    cx + w * 0.20f, cy + h * 0.22f
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                        }
                        drawPath(cradle, Color.White, style = Stroke(strokeW * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawLine(Color.White, Offset(cx, cy + h * 0.22f), Offset(cx, cy + h * 0.33f), strokeW * 0.85f, StrokeCap.Round)
                        drawLine(Color.White, Offset(cx - w * 0.11f, cy + h * 0.33f), Offset(cx + w * 0.11f, cy + h * 0.33f), strokeW * 0.85f, StrokeCap.Round)
                    }
                    isSpeaking -> {
                        // Real audio-scaled 5-bar outgoing waveform
                        val offsets = listOf(-0.22f, -0.11f, 0f, 0.11f, 0.22f)
                        val weights = listOf(0.45f, 0.78f, 1.0f, 0.78f, 0.45f)
                        offsets.forEachIndexed { idx, ox ->
                            val hFactor = (0.14f + safeAudio * 0.40f * weights[idx]).coerceIn(0.12f, 0.56f)
                            val halfH = h * hFactor / 2f
                            drawLine(
                                color = Color.White,
                                start = Offset(cx + w * ox, cy - halfH),
                                end = Offset(cx + w * ox, cy + halfH),
                                strokeWidth = strokeW * 0.92f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    isThinking -> {
                        // Three glowing processing dots
                        val dotOffsets = listOf(-0.18f, 0f, 0.18f)
                        dotOffsets.forEachIndexed { idx, ox ->
                            val pulse = if (reducedMotion) 0.9f else (0.55f + 0.45f * sin(animTime * 4.5f - idx * 0.9f))
                            drawCircle(
                                color = Color.White.copy(alpha = pulse),
                                radius = w * 0.056f * (0.85f + 0.25f * pulse),
                                center = Offset(cx + w * ox, cy)
                            )
                        }
                    }
                    else -> {
                        // Idle / Error / Executing: crisp prominent microphone silhouette
                        val capW = w * 0.21f
                        val capH = h * 0.31f
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - capW / 2f, cy - capH * 0.72f),
                            size = Size(capW, capH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(capW / 2f, capW / 2f)
                        )
                        val cradle = Path().apply {
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(
                                    cx - w * 0.20f, cy - h * 0.14f,
                                    cx + w * 0.20f, cy + h * 0.22f
                                ),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                        }
                        drawPath(cradle, Color.White, style = Stroke(strokeW * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawLine(Color.White, Offset(cx, cy + h * 0.22f), Offset(cx, cy + h * 0.33f), strokeW * 0.85f, StrokeCap.Round)
                        drawLine(Color.White, Offset(cx - w * 0.11f, cy + h * 0.33f), Offset(cx + w * 0.11f, cy + h * 0.33f), strokeW * 0.85f, StrokeCap.Round)
                    }
                }
            }
        }
    }
}
