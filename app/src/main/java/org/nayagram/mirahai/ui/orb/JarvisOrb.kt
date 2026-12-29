package org.nayagram.mirahai.ui.orb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Signature 3D Orbital Voice Action Button inspired by futuristic Jarvis HUDs.
 * Combines 3 tilted rotating 3D elliptical orbits, depth-sorted orbiting energy nodes,
 * a calibrated outer dial ring, and a voice-reactive Fibonacci particle core.
 */
@Composable
fun JarvisOrb(
    orbState: OrbState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    isError: Boolean = false,
    pulseEnabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalJarvisPalette.current
    val sphere = remember { FibonacciSphere(pointCount = 140) }

    val currentState by androidx.compose.runtime.rememberUpdatedState(orbState)
    val currentAudio by androidx.compose.runtime.rememberUpdatedState(audioLevel.coerceIn(0f, 1f))
    val currentPulse by androidx.compose.runtime.rememberUpdatedState(pulseEnabled)

    var orbitPhase by remember { mutableFloatStateOf(0f) }
    var dialAngle by remember { mutableFloatStateOf(0f) }
    var sphereAngleY by remember { mutableFloatStateOf(0f) }
    var sphereAngleX by remember { mutableFloatStateOf(0.28f) }
    var smoothedAudio by remember { mutableFloatStateOf(0f) }
    var corePulse by remember { mutableFloatStateOf(1f) }
    var elapsed by remember { mutableFloatStateOf(0f) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isStarted) {
        if (!isStarted) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val minFrameNanos = if (currentState == OrbState.STANDBY) 28_000_000L else 16_000_000L
                if (lastNanos != 0L && (nanos - lastNanos) < minFrameNanos) return@withFrameNanos
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                elapsed += dt

                val audioTarget = if (currentPulse) currentAudio else 0f
                val audioDamp = (1f - kotlin.math.exp(-dt * 12f)).coerceIn(0f, 1f)
                smoothedAudio += (audioTarget - smoothedAudio) * audioDamp

                val (targetOrbitSpeed, targetDialSpeed, targetSphereSpeed, targetPulse) = when (currentState) {
                    OrbState.STANDBY -> Quad(0.95f, 14f, 0.34f, 0.98f + sin(elapsed * 1.8f) * 0.025f)
                    OrbState.LISTENING -> Quad(1.80f, 36f, 0.65f, 1.02f + smoothedAudio * 0.18f)
                    OrbState.THINKING -> Quad(2.75f, 72f, 1.20f, 0.99f + sin(elapsed * 5.0f) * 0.04f)
                    OrbState.SPEAKING -> Quad(2.25f, 48f, 0.88f, 1.02f + smoothedAudio * 0.24f)
                    OrbState.EXECUTING -> Quad(3.20f, 96f, 1.45f, 1.04f + sin(elapsed * 6.8f) * 0.045f)
                    OrbState.SUCCESS -> Quad(1.40f, 24f, 0.50f, 1.08f)
                    OrbState.ERROR -> Quad(0.75f, -20f, 0.25f, 0.98f + sin(elapsed * 7.5f) * 0.03f)
                }

                val damp = (1f - kotlin.math.exp(-dt * 7f)).coerceIn(0f, 1f)
                corePulse += (targetPulse - corePulse) * damp
                orbitPhase = (orbitPhase + targetOrbitSpeed * dt) % (2f * PI.toFloat() * 12f)
                dialAngle = (dialAngle + targetDialSpeed * dt) % 360f
                sphereAngleY = (sphereAngleY + targetSphereSpeed * dt) % (2f * PI.toFloat())
                sphereAngleX = 0.26f + sin(elapsed * 0.55f) * 0.12f
            }
        }
    }

    val tapModifier = if (onClick != null) {
        Modifier
            .pointerInput(onClick) {
                detectTapGestures(onTap = { onClick() })
            }
            .semantics {
                contentDescription = when (orbState) {
                    OrbState.STANDBY -> "Start Mirah AI live voice"
                    OrbState.LISTENING -> "Mirah AI is listening. Tap to stop."
                    OrbState.THINKING -> "Mirah AI is thinking. Tap to stop."
                    OrbState.SPEAKING -> "Mirah AI is speaking. Tap to stop."
                    OrbState.EXECUTING -> "Mirah AI is executing a device action."
                    OrbState.SUCCESS -> "Action completed."
                    OrbState.ERROR -> "Voice error. Tap to retry."
                }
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
        val minDim = this.size.minDimension
        val center = Offset(cx, cy)

        val primaryColor = when {
            isError || currentState == OrbState.ERROR -> Color(0xFFFB7185)
            currentState == OrbState.LISTENING -> Color(0xFF34D399)
            currentState == OrbState.THINKING -> Color(0xFFFBBF24)
            currentState == OrbState.SPEAKING -> Color(0xFF22D3EE)
            currentState == OrbState.EXECUTING -> Color(0xFF38BDF8)
            currentState == OrbState.SUCCESS -> Color(0xFF10B981)
            else -> Color(0xFF22D3EE)
        }
        val secondaryColor = when {
            isError || currentState == OrbState.ERROR -> Color(0xFFE11D48)
            currentState == OrbState.LISTENING -> Color(0xFF06B6D4)
            currentState == OrbState.THINKING -> Color(0xFF3B82F6)
            currentState == OrbState.SPEAKING -> Color(0xFF2563EB)
            currentState == OrbState.EXECUTING -> Color(0xFF8B5CF6)
            currentState == OrbState.SUCCESS -> Color(0xFF22D3EE)
            else -> Color(0xFF2563EB)
        }
        val highlightColor = Color(0xFFE0F2FE)

        // 1. Ambient outer glow halo
        val haloRadius = minDim * (0.49f + smoothedAudio * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = if (currentState == OrbState.STANDBY) 0.30f else 0.48f),
                    secondaryColor.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = center,
                radius = haloRadius
            ),
            radius = haloRadius,
            center = center
        )

        // 2. Calibrated outer Jarvis dial ring & ticks
        val dialRadius = minDim * 0.455f
        drawCircle(
            color = primaryColor.copy(alpha = 0.28f),
            radius = dialRadius,
            center = center,
            style = Stroke(width = 1.2f)
        )
        val tickCount = 24
        for (i in 0 until tickCount) {
            val deg = dialAngle + i * (360f / tickCount)
            val rad = deg * (PI / 180.0)
            val isMajor = i % 6 == 0
            val innerR = dialRadius - (if (isMajor) minDim * 0.032f else minDim * 0.017f)
            val outerR = dialRadius + (if (isMajor) minDim * 0.012f else 0f)
            drawLine(
                color = primaryColor.copy(alpha = if (isMajor) 0.85f else 0.32f),
                start = Offset(cx + cos(rad).toFloat() * innerR, cy + sin(rad).toFloat() * innerR),
                end = Offset(cx + cos(rad).toFloat() * outerR, cy + sin(rad).toFloat() * outerR),
                strokeWidth = if (isMajor) 2.2f else 1.2f,
                cap = StrokeCap.Round
            )
        }

        // 3. Sweeping precision arcs
        val arcRadius = minDim * 0.415f
        val arcTopLeft = Offset(cx - arcRadius, cy - arcRadius)
        val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
        drawArc(
            color = primaryColor.copy(alpha = 0.78f),
            startAngle = dialAngle * 1.4f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 2.8f, cap = StrokeCap.Round)
        )
        drawArc(
            color = secondaryColor.copy(alpha = 0.68f),
            startAngle = (dialAngle * 1.4f + 180f) % 360f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )

        // 4. Back halves of the 3 tilted 3D orbital rings
        val orbitRadius = minDim * (0.37f + smoothedAudio * 0.025f)
        val orbits = listOf(
            OrbitConfig(tiltX = 1.08f, tiltZ = 0.32f, speed = 1.0f, phaseOffset = 0f, color = primaryColor),
            OrbitConfig(tiltX = -0.96f, tiltZ = -0.58f, speed = -1.25f, phaseOffset = 2.1f, color = secondaryColor),
            OrbitConfig(tiltX = 0.48f, tiltZ = 1.38f, speed = 0.85f, phaseOffset = 4.2f, color = highlightColor.copy(alpha = 0.85f))
        )

        for (orb in orbits) {
            drawOrbitRingHalf(cx, cy, orbitRadius, orb, orbitPhase, frontPass = false)
        }

        // 5. Inner translucent 3D glass sphere core
        val coreRadius = minDim * 0.255f * corePulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.34f),
                    secondaryColor.copy(alpha = 0.22f),
                    Color(0xFF030D20).copy(alpha = 0.90f)
                ),
                center = Offset(cx - coreRadius * 0.22f, cy - coreRadius * 0.22f),
                radius = coreRadius * 1.25f
            ),
            radius = coreRadius,
            center = center
        )
        drawCircle(
            color = primaryColor.copy(alpha = 0.72f),
            radius = coreRadius,
            center = center,
            style = Stroke(width = 1.6f)
        )

        // 6. Inner Fibonacci 3D particle lattice
        val projected = ArrayList<FibonacciSphere.ProjectedPoint>(sphere.points.size)
        for (p in sphere.points) {
            projected.add(sphere.project(p, sphereAngleY, sphereAngleX, coreRadius * 0.86f, cx, cy))
        }
        projected.sortBy { it.depth }
        val baseDotPx = minDim * 0.0085f
        for (pt in projected) {
            val depthNorm = ((pt.depth + 1f) * 0.5f).coerceIn(0f, 1f)
            val r = baseDotPx * (0.45f + 0.85f * depthNorm) * pt.perspective
            val a = (0.18f + 0.78f * depthNorm).coerceIn(0.08f, 1f)
            drawCircle(
                color = lerp(secondaryColor, highlightColor, depthNorm * 0.8f).copy(alpha = a),
                radius = r,
                center = Offset(pt.screenX, pt.screenY)
            )
        }

        // 7. Central radiant arc-reactor core & glass specular arc
        val sparkRadius = coreRadius * (0.28f + smoothedAudio * 0.16f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    primaryColor.copy(alpha = 0.75f),
                    Color.Transparent
                ),
                center = center,
                radius = sparkRadius * 1.8f
            ),
            radius = sparkRadius * 1.8f,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = sparkRadius * 0.42f,
            center = center
        )

        // 8. Front halves of the 3D orbital rings + orbiting glowing nodes
        for (orb in orbits) {
            drawOrbitRingHalf(cx, cy, orbitRadius, orb, orbitPhase, frontPass = true)
            drawOrbitNode(cx, cy, orbitRadius, orb, orbitPhase)
        }

        // Keep unused palette reference quiet if needed in future themes
        if (palette.isDark && false) {
            drawCircle(color = palette.cyan, radius = 0f, center = center)
        }
    }
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

private data class OrbitConfig(
    val tiltX: Float,
    val tiltZ: Float,
    val speed: Float,
    val phaseOffset: Float,
    val color: Color
)

private fun projectOrbitPoint(
    cx: Float,
    cy: Float,
    radius: Float,
    theta: Float,
    tiltX: Float,
    tiltZ: Float
): Triple<Float, Float, Float> {
    val x0 = cos(theta) * radius
    val y0 = sin(theta) * radius
    // Rotate around X axis to create 3D ellipse tilt
    val y1 = y0 * cos(tiltX)
    val z1 = y0 * sin(tiltX)
    // Rotate around Z axis to orient the orbital plane
    val x2 = x0 * cos(tiltZ) - y1 * sin(tiltZ)
    val y2 = x0 * sin(tiltZ) + y1 * cos(tiltZ)
    val perspective = 1f / (1f - (z1 / (radius * 4.2f)))
    return Triple(cx + x2 * perspective, cy + y2 * perspective, z1 / radius)
}

private fun DrawScope.drawOrbitRingHalf(
    cx: Float,
    cy: Float,
    radius: Float,
    orb: OrbitConfig,
    orbitPhase: Float,
    frontPass: Boolean
) {
    val segments = 56
    val step = (2f * PI.toFloat()) / segments
    val path = Path()
    var drawing = false
    val twist = orb.tiltZ + sin(orbitPhase * 0.25f + orb.phaseOffset) * 0.08f
    for (i in 0..segments) {
        val theta = i * step
        val (px, py, depth) = projectOrbitPoint(cx, cy, radius, theta, orb.tiltX, twist)
        val isFront = depth >= 0f
        if (isFront == frontPass) {
            if (!drawing) {
                path.moveTo(px, py)
                drawing = true
            } else {
                path.lineTo(px, py)
            }
        } else if (drawing) {
            drawPath(
                path = path,
                color = orb.color.copy(alpha = if (frontPass) 0.72f else 0.22f),
                style = Stroke(width = if (frontPass) 2.2f else 1.2f, cap = StrokeCap.Round)
            )
            path.reset()
            drawing = false
        }
    }
    if (drawing) {
        drawPath(
            path = path,
            color = orb.color.copy(alpha = if (frontPass) 0.72f else 0.22f),
            style = Stroke(width = if (frontPass) 2.2f else 1.2f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawOrbitNode(
    cx: Float,
    cy: Float,
    radius: Float,
    orb: OrbitConfig,
    orbitPhase: Float
) {
    val twist = orb.tiltZ + sin(orbitPhase * 0.25f + orb.phaseOffset) * 0.08f
    val headTheta = orbitPhase * orb.speed + orb.phaseOffset
    // Luminous comet trail
    for (k in 5 downTo 1) {
        val trailTheta = headTheta - (if (orb.speed >= 0f) 1f else -1f) * k * 0.09f
        val (tx, ty, depth) = projectOrbitPoint(cx, cy, radius, trailTheta, orb.tiltX, twist)
        val depthBoost = (0.55f + depth * 0.45f).coerceIn(0.25f, 1f)
        drawCircle(
            color = orb.color.copy(alpha = (0.52f / k) * depthBoost),
            radius = (4.5f - k * 0.55f).coerceAtLeast(1.2f),
            center = Offset(tx, ty)
        )
    }
    val (hx, hy, depth) = projectOrbitPoint(cx, cy, radius, headTheta, orb.tiltX, twist)
    val scale = (0.78f + depth * 0.35f).coerceIn(0.55f, 1.25f)
    drawCircle(
        color = orb.color.copy(alpha = 0.45f),
        radius = 9.5f * scale,
        center = Offset(hx, hy)
    )
    drawCircle(
        color = Color.White,
        radius = 3.8f * scale,
        center = Offset(hx, hy)
    )
}
