package org.nayagram.mirahai.ui.orb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.sin

/**
 * Native Jetpack Compose Canvas 3D Fibonacci dot-sphere orb with subtle energy rings.
 */
@Composable
fun JarvisOrb(
    state: OrbState,
    audioLevel: Float,
    pulseEnabled: Boolean = true,
    size: Dp = 260.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    val palette = LocalJarvisPalette.current
    val sphere = remember { FibonacciSphere() }

    val currentState by rememberUpdatedState(state)
    val currentAudio by rememberUpdatedState(audioLevel.coerceIn(0f, 1f))
    val currentPulse by rememberUpdatedState(pulseEnabled)

    var angleY by remember { mutableFloatStateOf(0f) }
    var angleX by remember { mutableFloatStateOf(0.22f) }
    var ringAngle by remember { mutableFloatStateOf(0f) }
    var smoothedAudio by remember { mutableFloatStateOf(0f) }
    var radiusScale by remember { mutableFloatStateOf(1f) }
    var dotScale by remember { mutableFloatStateOf(1f) }
    var orbAlpha by remember { mutableFloatStateOf(0.54f) }
    var elapsedTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                elapsedTime += dt

                val audioDamp = (1f - kotlin.math.exp(-14f * dt))
                smoothedAudio += (currentAudio - smoothedAudio) * audioDamp

                val activePulse = if (currentPulse) 1f else 0f
                val targetSpeedY: Float
                val targetRingSpeed: Float
                val targetRadiusScale: Float
                val targetDotScale: Float
                val targetAlpha: Float

                when (currentState) {
                    OrbState.STANDBY -> {
                        val breath = sin(elapsedTime * 1.5f) * 0.025f * activePulse
                        targetSpeedY = 0.22f
                        targetRingSpeed = 8f
                        targetRadiusScale = 1f + breath
                        targetDotScale = 1f
                        targetAlpha = 0.54f
                    }
                    OrbState.LISTENING -> {
                        val spread = smoothedAudio * 0.24f * activePulse
                        targetSpeedY = 0.55f + smoothedAudio * 0.35f
                        targetRingSpeed = 24f + smoothedAudio * 45f
                        targetRadiusScale = 1.03f + spread
                        targetDotScale = 1.0f + smoothedAudio * 0.20f * activePulse
                        targetAlpha = 0.94f
                    }
                    OrbState.THINKING -> {
                        val subtle = sin(elapsedTime * 4.5f) * 0.03f * activePulse
                        targetSpeedY = 1.65f
                        targetRingSpeed = 72f
                        targetRadiusScale = 0.95f + subtle
                        targetDotScale = 0.78f
                        targetAlpha = 0.90f
                    }
                    OrbState.SPEAKING -> {
                        val pulse = smoothedAudio * 0.32f * activePulse
                        targetSpeedY = 0.78f + smoothedAudio * 0.45f
                        targetRingSpeed = 38f + smoothedAudio * 55f
                        targetRadiusScale = 1.04f + pulse
                        targetDotScale = 1.0f + smoothedAudio * 0.52f * activePulse
                        targetAlpha = 1.0f
                    }
                }

                val paramDamp = 1f - kotlin.math.exp(-8f * dt)
                radiusScale += (targetRadiusScale - radiusScale) * paramDamp
                dotScale += (targetDotScale - dotScale) * paramDamp
                orbAlpha += (targetAlpha - orbAlpha) * paramDamp

                angleY = (angleY + targetSpeedY * dt) % (2f * PI.toFloat())
                angleX = 0.22f + sin(elapsedTime * 0.4f) * 0.08f
                ringAngle = (ringAngle + targetRingSpeed * dt) % 360f
            }
        }
    }

    val tapModifier = if (onClick != null) {
        Modifier.pointerInput(onClick) {
            detectTapGestures(onTap = { onClick() })
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(tapModifier)
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseRadius = (this.size.minDimension * 0.33f) * radiusScale
        val baseDotPx = this.size.minDimension * 0.0068f * dotScale
        val center = Offset(cx, cy)

        val coreTint = when {
            isError -> palette.error
            currentState == OrbState.LISTENING -> palette.emerald
            currentState == OrbState.SPEAKING -> palette.cyan
            else -> palette.accent
        }
        val secondaryTint = when {
            isError -> palette.error.copy(alpha = 0.6f)
            currentState == OrbState.SPEAKING -> palette.emerald
            else -> palette.cyan
        }

        val haloRadius = this.size.minDimension * (0.44f + smoothedAudio * 0.08f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreTint.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                    secondaryTint.copy(alpha = if (palette.isDark) 0.08f else 0.04f),
                    palette.background.copy(alpha = 0f)
                ),
                center = center,
                radius = haloRadius
            ),
            radius = haloRadius,
            center = center
        )

        val outerRingRadius = this.size.minDimension * (0.42f + smoothedAudio * 0.03f)
        drawCircle(
            color = secondaryTint.copy(alpha = if (currentState == OrbState.STANDBY) 0.18f else 0.32f),
            radius = outerRingRadius,
            center = center,
            style = Stroke(width = 1.4f)
        )
        val arcTopLeft = Offset(cx - outerRingRadius - 6f, cy - outerRingRadius - 6f)
        val arcSize = Size((outerRingRadius + 6f) * 2f, (outerRingRadius + 6f) * 2f)
        val arcAlpha = if (currentState == OrbState.STANDBY) 0.28f else 0.72f
        drawArc(
            color = coreTint.copy(alpha = arcAlpha),
            startAngle = ringAngle,
            sweepAngle = 58f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round)
        )
        drawArc(
            color = secondaryTint.copy(alpha = arcAlpha * 0.85f),
            startAngle = (ringAngle + 180f) % 360f,
            sweepAngle = 42f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )

        val projected = ArrayList<FibonacciSphere.ProjectedPoint>(sphere.points.size)
        for (p in sphere.points) {
            projected.add(sphere.project(p, angleY, angleX, baseRadius, cx, cy))
        }
        projected.sortBy { it.depth }

        for (pt in projected) {
            val depthNorm = ((pt.depth + 1f) * 0.5f).coerceIn(0f, 1f)
            val radius = baseDotPx * (0.45f + 0.85f * depthNorm) * pt.perspective
            val alpha = ((0.20f + 0.80f * depthNorm) * orbAlpha).coerceIn(0.06f, 1f)
            val dotTint = lerp(coreTint, secondaryTint, depthNorm * 0.65f)
            drawCircle(
                color = dotTint.copy(alpha = alpha),
                radius = radius,
                center = Offset(pt.screenX, pt.screenY)
            )
        }
    }
}
