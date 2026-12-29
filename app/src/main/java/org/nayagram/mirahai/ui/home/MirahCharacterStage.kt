package org.nayagram.mirahai.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlin.math.cos
import kotlin.math.sin
import org.nayagram.mirahai.data.MirahMood
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.live.LiveVoiceState

private data class AmbientParticle(
    val xFrac: Float,
    val yOffset: Float,
    val radiusPx: Float,
    val speed: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phase: Float,
    val isAccent: Boolean
)

/**
 * Full-bleed living conversation stage displaying the selected Mirah AI illustrated theme
 * with smooth breathing/parallax motion, floating ambient bokeh/particles, Jarvis HUD
 * reticle geometry, and expressive mood/voice atmosphere overlays.
 */
@Composable
fun MirahCharacterStage(
    sceneTheme: MirahSceneTheme,
    liveVoiceState: LiveVoiceState,
    mood: MirahMood,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false
) {
    val accent = sceneTheme.accentColor()
    val secondary = sceneTheme.secondaryColor()
    val glow = sceneTheme.glowColor()
    val clampedAudio = audioLevel.coerceIn(0f, 1f)

    val particles = remember {
        List(28) { idx ->
            val seed = idx + 1
            AmbientParticle(
                xFrac = ((seed * 37) % 97) / 100f + 0.015f,
                yOffset = ((seed * 53) % 100) / 100f,
                radiusPx = 2.0f + (seed % 5) * 1.15f,
                speed = 0.018f + (seed % 7) * 0.0045f,
                swayAmp = 0.010f + (seed % 4) * 0.006f,
                swayFreq = 0.6f + (seed % 5) * 0.25f,
                phase = seed * 1.13f,
                isAccent = seed % 3 == 0
            )
        }
    }

    // Lifecycle-paused clock: 30 fps gentle idle to save battery, 60 fps during active voice
    val activeVoice = liveVoiceState == LiveVoiceState.LISTENING ||
        liveVoiceState == LiveVoiceState.SPEAKING ||
        liveVoiceState == LiveVoiceState.THINKING ||
        liveVoiceState == LiveVoiceState.CONNECTING
    val timeSec by rememberLifecycleAnimationTime(
        active = !reducedMotion,
        targetFps = if (activeVoice) 50 else 30
    )
    var smoothAudio by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(clampedAudio) {
        smoothAudio += (clampedAudio - smoothAudio) * 0.42f
    }

    // Subtle human-like breathing, floating sway, and audio-reactive presence
    val breathRate = when (liveVoiceState) {
        LiveVoiceState.SPEAKING -> 2.8f
        LiveVoiceState.LISTENING -> 1.9f
        LiveVoiceState.THINKING, LiveVoiceState.CONNECTING -> 2.3f
        else -> 1.45f
    }
    val breathWave = sin(timeSec * breathRate)
    val swayWave = sin(timeSec * 0.72f)
    val microTilt = when (liveVoiceState) {
        LiveVoiceState.SPEAKING -> sin(timeSec * 3.1f) * (0.45f + smoothAudio * 0.45f)
        LiveVoiceState.LISTENING -> sin(timeSec * 1.1f) * 0.42f
        LiveVoiceState.THINKING -> cos(timeSec * 1.4f) * 0.35f
        else -> sin(timeSec * 0.55f) * 0.22f
    }
    val stageScale = 1.035f + breathWave * 0.010f + when (liveVoiceState) {
        LiveVoiceState.SPEAKING -> smoothAudio * 0.022f
        LiveVoiceState.LISTENING -> 0.008f + smoothAudio * 0.010f
        else -> 0f
    }
    val translateY = breathWave * -5.5f + if (liveVoiceState == LiveVoiceState.SPEAKING) -smoothAudio * 5f else 0f
    val translateX = swayWave * 4.5f

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF020712))) {
        // 1. Selected character scene (Crossfade on theme switch)
        Crossfade(
            targetState = sceneTheme,
            animationSpec = tween(420),
            label = "mirah_scene_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { targetTheme ->
            val resId = targetTheme.drawableResOrNull()
            if (resId != null) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "Mirah AI theme ${targetTheme.title}",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = stageScale
                            scaleY = stageScale
                            translationX = translateX
                            translationY = translateY
                            rotationZ = microTilt
                        }
                )
            } else {
                // Minimal pure Jarvis dark-navy backdrop
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF0A2242),
                                    Color(0xFF040D1D),
                                    Color(0xFF02060F)
                                )
                            )
                        )
                )
            }
        }

        // 2. Mood-reactive atmospheric tint veil
        val moodVeilColor = when (mood) {
            MirahMood.HAPPY -> Color(0xFF38BDF8).copy(alpha = 0.08f + 0.05f * sin(timeSec * 2.4f).coerceAtLeast(0f))
            MirahMood.EMPATHY -> Color(0xFF1E3A8A).copy(alpha = 0.24f)
            MirahMood.ALERT -> Color(0xFF991B1B).copy(alpha = 0.14f + 0.08f * sin(timeSec * 4.0f).coerceAtLeast(0f))
            MirahMood.LISTENING -> Color(0xFF059669).copy(alpha = 0.08f + smoothAudio * 0.06f)
            MirahMood.THINKING -> Color(0xFF0369A1).copy(alpha = 0.10f)
            MirahMood.SPEAKING -> accent.copy(alpha = 0.06f + smoothAudio * 0.08f)
            MirahMood.CALM -> Color.Transparent
        }
        if (moodVeilColor.alpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(moodVeilColor)
            )
        }

        // 3. Ambient particles, voice waves, mood sparkles/rain & Jarvis HUD reticle arcs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft aurora drifting glows at upper edges
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glow.copy(alpha = 0.22f + smoothAudio * 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.20f + 0.08f * sin(timeSec * 0.4f)), h * 0.18f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * (0.20f + 0.08f * sin(timeSec * 0.4f)), h * 0.18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.16f + smoothAudio * 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.82f + 0.07f * cos(timeSec * 0.35f)), h * 0.32f),
                    radius = w * 0.50f
                ),
                radius = w * 0.50f,
                center = Offset(w * (0.82f + 0.07f * cos(timeSec * 0.35f)), h * 0.32f)
            )

            // Minimal HUD rotating radar geometry when no portrait image is shown
            if (!sceneTheme.isPortraitScene) {
                val center = Offset(w / 2f, h * 0.40f)
                for (rIdx in 1..4) {
                    val rr = w * (0.14f * rIdx)
                    drawCircle(
                        color = accent.copy(alpha = 0.12f / rIdx + 0.05f),
                        radius = rr,
                        center = center,
                        style = Stroke(width = 1.2f)
                    )
                }
                val sweepDeg = (timeSec * 28f) % 360f
                val arcR = w * 0.42f
                drawArc(
                    color = accent.copy(alpha = 0.32f),
                    startAngle = sweepDeg,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcR, center.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 2.0f, cap = StrokeCap.Round)
                )
            }

            // Concentric soundwave halo pulsing softly around upper portrait during voice activity
            if (liveVoiceState == LiveVoiceState.SPEAKING || liveVoiceState == LiveVoiceState.LISTENING) {
                val waveCenter = Offset(w * 0.5f, h * 0.25f)
                val waveColor = if (liveVoiceState == LiveVoiceState.LISTENING) Color(0xFF10B981) else accent
                for (i in 0..2) {
                    val progress = ((timeSec * 0.65f + i * 0.33f) % 1f)
                    val radius = w * (0.18f + progress * (0.34f + smoothAudio * 0.12f))
                    val alpha = (1f - progress) * (0.28f + smoothAudio * 0.25f)
                    drawCircle(
                        color = waveColor.copy(alpha = alpha.coerceIn(0f, 0.55f)),
                        radius = radius,
                        center = waveCenter,
                        style = Stroke(width = 1.8f)
                    )
                }
            }

            // Thinking rotating segmented frame arcs
            if (liveVoiceState == LiveVoiceState.THINKING || liveVoiceState == LiveVoiceState.CONNECTING) {
                val thinkCenter = Offset(w * 0.5f, h * 0.26f)
                val r = w * 0.36f
                val startBase = (timeSec * 85f) % 360f
                for (k in 0..3) {
                    drawArc(
                        color = Color(0xFFFBBF24).copy(alpha = 0.35f),
                        startAngle = startBase + k * 90f,
                        sweepAngle = 42f,
                        useCenter = false,
                        topLeft = Offset(thinkCenter.x - r, thinkCenter.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = 2.0f, cap = StrokeCap.Round)
                    )
                }
            }

            // Floating ambient bokeh particles (or soft falling droplets in EMPATHY mood)
            for (p in particles) {
                val driftY = if (mood == MirahMood.EMPATHY) {
                    (p.yOffset + timeSec * p.speed * 3.4f) % 1f
                } else {
                    1f - ((p.yOffset + timeSec * p.speed) % 1f)
                }
                val px = ((p.xFrac + sin(timeSec * p.swayFreq + p.phase) * p.swayAmp) * w).coerceIn(0f, w)
                val py = driftY * h
                val twinkle = (0.35f + 0.65f * ((sin(timeSec * 2.2f + p.phase) + 1f) * 0.5f))
                val alpha = (twinkle * (0.28f + smoothAudio * 0.24f)).coerceIn(0.08f, 0.72f)
                val pColor = when {
                    mood == MirahMood.EMPATHY -> Color(0xFF93C5FD)
                    mood == MirahMood.HAPPY && p.isAccent -> Color(0xFFFDE68A)
                    mood == MirahMood.ALERT && p.isAccent -> Color(0xFFFCA5A5)
                    p.isAccent -> secondary
                    else -> accent
                }
                if (mood == MirahMood.EMPATHY) {
                    drawLine(
                        color = pColor.copy(alpha = alpha * 0.85f),
                        start = Offset(px, py - 12f),
                        end = Offset(px, py + 4f),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round
                    )
                } else {
                    // Subtle sparkle cross for happy mood highlights
                    if (mood == MirahMood.HAPPY && p.isAccent) {
                        val s = p.radiusPx * 2.1f
                        drawLine(pColor.copy(alpha = alpha), Offset(px - s, py), Offset(px + s, py), 1.4f, StrokeCap.Round)
                        drawLine(pColor.copy(alpha = alpha), Offset(px, py - s), Offset(px, py + s), 1.4f, StrokeCap.Round)
                    } else {
                        drawCircle(
                            color = pColor.copy(alpha = alpha * 0.42f),
                            radius = p.radiusPx * 2.4f,
                            center = Offset(px, py)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = alpha * 0.9f),
                            radius = p.radiusPx * 0.65f,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // Subtle robotic holographic scanline sweeping smoothly down the stage
            val scanProgress = (timeSec * 0.14f) % 1f
            val scanY = scanProgress * h
            val scanBand = 96f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accent.copy(alpha = if (activeVoice) 0.11f else 0.055f),
                        Color.Transparent
                    ),
                    startY = scanY - scanBand,
                    endY = scanY + scanBand
                ),
                topLeft = Offset(0f, (scanY - scanBand).coerceAtLeast(0f)),
                size = Size(w, scanBand * 2f)
            )
            drawLine(
                color = accent.copy(alpha = if (activeVoice) 0.24f else 0.11f),
                start = Offset(0f, scanY),
                end = Offset(w, scanY),
                strokeWidth = 1.1f
            )

            // Precision holographic iris/frame ring orbiting gently behind the character
            val reticleCenter = Offset(w * 0.56f, h * 0.24f)
            val reticleR = w * 0.31f
            val reticleDeg = (timeSec * (if (activeVoice) 26f else 10f)) % 360f
            drawCircle(
                color = accent.copy(alpha = if (activeVoice) 0.22f else 0.11f),
                radius = reticleR,
                center = reticleCenter,
                style = Stroke(width = 1.1f)
            )
            drawArc(
                color = accent.copy(alpha = if (activeVoice) 0.42f else 0.20f),
                startAngle = reticleDeg,
                sweepAngle = 46f,
                useCenter = false,
                topLeft = Offset(reticleCenter.x - reticleR - 8f, reticleCenter.y - reticleR - 8f),
                size = Size((reticleR + 8f) * 2f, (reticleR + 8f) * 2f),
                style = Stroke(width = 1.8f, cap = StrokeCap.Round)
            )
            drawArc(
                color = secondary.copy(alpha = if (activeVoice) 0.35f else 0.15f),
                startAngle = (reticleDeg + 180f) % 360f,
                sweepAngle = 36f,
                useCenter = false,
                topLeft = Offset(reticleCenter.x - reticleR - 8f, reticleCenter.y - reticleR - 8f),
                size = Size((reticleR + 8f) * 2f, (reticleR + 8f) * 2f),
                style = Stroke(width = 1.5f, cap = StrokeCap.Round)
            )

            // Ultra-fine Jarvis corner brackets framing the live stage
            val pad = 28f
            val len = 34f
            val bracketColor = accent.copy(alpha = 0.42f)
            val stroke = 2.0f
            // Top-left
            drawLine(bracketColor, Offset(pad, pad), Offset(pad + len, pad), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + len), stroke, StrokeCap.Round)
            // Top-right
            drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad - len, pad), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad, pad + len), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(bracketColor, Offset(pad, h - pad), Offset(pad + len, h - pad), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(pad, h - pad), Offset(pad, h - pad - len), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad - len, h - pad), stroke, StrokeCap.Round)
            drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - len), stroke, StrokeCap.Round)
        }

        // 4. Legibility top scrim
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxSize(1f)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xB0072046),
                        0.18f to Color(0x3D092A5A),
                        0.36f to Color.Transparent,
                        0.52f to Color.Transparent,
                        0.68f to Color(0x8A082148),
                        0.84f to Color(0xC8071D3E),
                        1.0f to Color(0xEA061935)
                    )
                )
        )
    }
}
