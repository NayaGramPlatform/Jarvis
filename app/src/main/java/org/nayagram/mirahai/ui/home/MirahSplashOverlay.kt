package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

private data class BootStage(
    val stepIndex: Int,
    val label: String,
    val offsetMs: Long,
    val cue: RoboticSoundCue?
)

private val BOOT_STAGES = listOf(
    BootStage(1, "Powering on", 0L, RoboticSoundCue.POWER_ON),
    BootStage(2, "Initializing neural core", 320L, RoboticSoundCue.AI_CORE_ACTIVATION),
    BootStage(3, "Calibrating voice engine", 680L, RoboticSoundCue.SCANNER),
    BootStage(4, "Checking capabilities", 1040L, null),
    BootStage(5, "Mirah AI ready", 1360L, RoboticSoundCue.SUCCESS)
)

/**
 * Brief, skippable, theme-aware cinematic startup sequence synchronized with
 * subtle original synthesized robotic audio cues and truthful AI readiness.
 */
@Composable
fun MirahSplashOverlay(
    visible: Boolean,
    reducedMotion: Boolean = false,
    connectionStatus: String = "Checking AI provider…",
    onPlayCue: (RoboticSoundCue) -> Unit = {},
    onFinished: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var stageIndex by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        if (reducedMotion) {
            stageIndex = BOOT_STAGES.lastIndex
            progress.snapTo(1f)
            onPlayCue(RoboticSoundCue.AI_CORE_ACTIVATION)
            delay(380L)
            onFinished()
            return@LaunchedEffect
        }
        onPlayCue(BOOT_STAGES.first().cue!!)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
        ) {
            val ms = (value * 1500f).toLong()
            val nextIdx = BOOT_STAGES.indexOfLast { ms >= it.offsetMs }.coerceAtLeast(0)
            if (nextIdx != stageIndex) {
                stageIndex = nextIdx
                BOOT_STAGES[nextIdx].cue?.let(onPlayCue)
            }
        }
        delay(220L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(300))
    ) {
        val currentStage = BOOT_STAGES.getOrElse(stageIndex) { BOOT_STAGES.last() }
        val p = progress.value.coerceIn(0f, 1f)
        val bgBrush = if (palette.isDark) {
            Brush.radialGradient(colors = listOf(Color(0xFF102A54), Color(0xFF0A1D3D), Color(0xFF061329)))
        } else {
            Brush.radialGradient(colors = listOf(Color.White, Color(0xFFEAF4FF), Color(0xFFF0ECFF)))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .safeDrawingPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            // Skippable pill top-right
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
                    .clip(RoundedCornerShape(JarvisRadii.pill))
                    .background(palette.glassSurface)
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(JarvisRadii.pill))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFinished
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Skip",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension * 0.44f
                        val innerR = size.minDimension * 0.34f
                        val angle = p * 360f

                        // Soft luminous neural bloom
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    palette.cyan.copy(alpha = if (palette.isDark) 0.34f else 0.24f),
                                    palette.accent.copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = outerR * 1.18f
                            ),
                            radius = outerR * 1.18f,
                            center = Offset(cx, cy)
                        )
                        // Base ring + animated scanner arc
                        drawCircle(
                            color = palette.accent.copy(alpha = 0.18f),
                            radius = outerR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawArc(
                            brush = Brush.sweepGradient(listOf(palette.accent, palette.cyan, palette.emerald, palette.accent)),
                            startAngle = angle,
                            sweepAngle = 90f + p * 180f,
                            useCenter = false,
                            topLeft = Offset(cx - outerR, cy - outerR),
                            size = Size(outerR * 2f, outerR * 2f),
                            style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = palette.emerald.copy(alpha = 0.78f),
                            startAngle = (360f - angle * 1.2f) % 360f,
                            sweepAngle = 86f,
                            useCenter = false,
                            topLeft = Offset(cx - innerR, cy - innerR),
                            size = Size(innerR * 2f, innerR * 2f),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    val logoScale = if (reducedMotion) 1f else (0.82f + p * 0.18f)
                    Box(
                        modifier = Modifier
                            .size(108.dp)
                            .graphicsLayer {
                                alpha = (0.35f + p * 0.65f).coerceIn(0f, 1f)
                                scaleX = logoScale
                                scaleY = logoScale
                            }
                            .shadow(14.dp, CircleShape, ambientColor = palette.accent.copy(alpha = 0.35f))
                            .clip(CircleShape)
                            .border(2.5.dp, Brush.linearGradient(listOf(palette.accent, palette.cyan, palette.emerald)), CircleShape),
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

                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Mirah AI",
                    style = JarvisTypography.displayLarge.copy(fontSize = 30.sp),
                    color = palette.primary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = currentStage.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (currentStage.stepIndex == BOOT_STAGES.size) palette.emerald else palette.accent
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .width(210.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(palette.divider)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(p)
                            .height(6.dp)
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Brush.horizontalGradient(listOf(palette.accent, palette.cyan, palette.emerald)))
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassBorder, RoundedCornerShape(JarvisRadii.pill))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if ("Setup" in connectionStatus) Color(0xFFD97706) else palette.emerald)
                    )
                    Text(
                        text = connectionStatus,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.secondary
                    )
                }
            }
        }
    }
}
