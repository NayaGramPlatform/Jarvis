package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.nayagram.mirahai.R
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.ui.theme.JarvisTypography

private data class BootStage(
    val stepIndex: Int,
    val label: String,
    val offsetMs: Long,
    val cue: RoboticSoundCue?
)

private val BOOT_STAGES = listOf(
    BootStage(1, "POWER INITIALIZATION", 0L, RoboticSoundCue.POWER_ON),
    BootStage(2, "ELECTRONIC STARTUP", 260L, RoboticSoundCue.ELECTRONIC_STARTUP),
    BootStage(3, "CIRCUIT ACTIVATION", 520L, null),
    BootStage(4, "AI CORE ACTIVATION", 780L, RoboticSoundCue.AI_CORE_ACTIVATION),
    BootStage(5, "VISUAL SCANNER ONLINE", 1080L, RoboticSoundCue.SCANNER),
    BootStage(6, "CHARACTER ACTIVATION", 1360L, null),
    BootStage(7, "MIRAH AI READY", 1600L, RoboticSoundCue.SUCCESS)
)

/**
 * Brief, skippable 7-step robotic boot sequence synchronized deterministically with
 * synthesized audio cues. Respects both `bootSoundEnabled` and `reducedMotion`.
 */
@Composable
fun MirahSplashOverlay(
    visible: Boolean,
    reducedMotion: Boolean = false,
    onPlayCue: (RoboticSoundCue) -> Unit = {},
    onFinished: () -> Unit
) {
    var stageIndex by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        if (reducedMotion) {
            stageIndex = BOOT_STAGES.lastIndex
            progress.snapTo(1f)
            onPlayCue(RoboticSoundCue.SUCCESS)
            delay(360L)
            onFinished()
            return@LaunchedEffect
        }
        val startMs = System.currentTimeMillis()
        for (i in BOOT_STAGES.indices) {
            val stage = BOOT_STAGES[i]
            val waitMs = stage.offsetMs - (System.currentTimeMillis() - startMs)
            if (waitMs > 0L) delay(waitMs)
            stageIndex = i
            stage.cue?.let(onPlayCue)
            val targetProgress = (i + 1).toFloat() / BOOT_STAGES.size.toFloat()
            progress.animateTo(targetProgress, tween(210, easing = FastOutSlowInEasing))
        }
        delay(280L)
        onFinished()
    }

    val currentStage = BOOT_STAGES.getOrElse(stageIndex) { BOOT_STAGES.last() }
    val p = progress.value.coerceIn(0f, 1f)

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(if (reducedMotion) 120 else 360, easing = FastOutSlowInEasing))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0A2448), Color(0xFF040E21), Color(0xFF020712))
                    )
                )
                .safeDrawingPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            // Skip pill top-right so users are never delayed
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF0B2240).copy(alpha = 0.85f))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFinished
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "SKIP",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.4.sp),
                    color = Color(0xFF7DD3FC)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(modifier = Modifier.size(216.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension * 0.45f
                        val innerR = size.minDimension * 0.35f
                        val angle = p * 360f

                        // Circuit rays activating from stage 3+
                        if (stageIndex >= 2) {
                            val rayAlpha = ((stageIndex - 1) / 4f).coerceIn(0.25f, 0.72f)
                            for (k in 0..3) {
                                val ang = (k * 90.0 + 45.0) * (Math.PI / 180.0)
                                val sx = cx + kotlin.math.cos(ang).toFloat() * (innerR * 0.85f)
                                val sy = cy + kotlin.math.sin(ang).toFloat() * (innerR * 0.85f)
                                val ex = cx + kotlin.math.cos(ang).toFloat() * (outerR * 1.15f)
                                val ey = cy + kotlin.math.sin(ang).toFloat() * (outerR * 1.15f)
                                val path = Path().apply { moveTo(sx, sy); lineTo(ex, ey) }
                                drawPath(path, Color(0xFF22D3EE).copy(alpha = rayAlpha * 0.65f), style = Stroke(2f, cap = StrokeCap.Round))
                                drawCircle(Color(0xFF67E8F9).copy(alpha = rayAlpha), radius = 3.2f, center = Offset(ex, ey))
                            }
                        }

                        // Core bloom activating stage 4+
                        if (stageIndex >= 3) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF22D3EE).copy(alpha = 0.35f), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = outerR * 1.18f
                                ),
                                radius = outerR * 1.18f,
                                center = Offset(cx, cy)
                            )
                        }

                        // Scanner arc activating stage 5+
                        drawCircle(
                            color = Color(0xFF22D3EE).copy(alpha = 0.22f),
                            radius = outerR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.6f)
                        )
                        drawArc(
                            color = Color(0xFF22D3EE).copy(alpha = 0.92f),
                            startAngle = angle,
                            sweepAngle = 76f + p * 140f,
                            useCenter = false,
                            topLeft = Offset(cx - outerR, cy - outerR),
                            size = Size(outerR * 2f, outerR * 2f),
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                        )
                        if (stageIndex >= 4) {
                            drawArc(
                                color = Color(0xFF10B981).copy(alpha = 0.85f),
                                startAngle = (360f - angle * 1.3f) % 360f,
                                sweepAngle = 82f,
                                useCenter = false,
                                topLeft = Offset(cx - innerR, cy - innerR),
                                size = Size(innerR * 2f, innerR * 2f),
                                style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Character logo activation (stage 6 reaches full brightness)
                    val logoAlpha = if (stageIndex >= 5) 1f else (0.28f + p * 0.72f)
                    val logoScale = if (reducedMotion) 1f else (0.76f + p * 0.24f)
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .graphicsLayer {
                                alpha = logoAlpha
                                scaleX = logoScale
                                scaleY = logoScale
                            }
                            .clip(CircleShape)
                            .border(2.2.dp, Color(0xFF22D3EE).copy(alpha = 0.92f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mirah_logo),
                            contentDescription = "Mirah AI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "MIRAH AI",
                    style = JarvisTypography.titleLight.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.2.sp
                    ),
                    color = Color(0xFFEFF6FF)
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = "[0${currentStage.stepIndex}/07]  ${currentStage.label}",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.6.sp),
                    color = if (currentStage.stepIndex == 7) Color(0xFF34D399) else Color(0xFF38BDF8)
                )

                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .width(196.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF0E2644))
                        .border(0.8.dp, Color(0xFF22D3EE).copy(alpha = 0.3f), RoundedCornerShape(999.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(p)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2563EB), Color(0xFF22D3EE), Color(0xFF10B981))
                                )
                            )
                    )
                }
            }
        }
    }
}
