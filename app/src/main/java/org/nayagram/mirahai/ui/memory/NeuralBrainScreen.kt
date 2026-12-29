package org.nayagram.mirahai.ui.memory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.nayagram.mirahai.data.ActivityStatus
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.data.NeuralBrainModel
import org.nayagram.mirahai.data.NeuralCoreState
import org.nayagram.mirahai.data.NeuralMemoryNode
import org.nayagram.mirahai.data.SystemActivityEvent
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.tools.ToolDispatcher
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

private data class SynapticArc(
    val x0: Float, val y0: Float,
    val cx: Float, val cy: Float,
    val x1: Float, val y1: Float,
    val phase: Float,
    val isBridge: Boolean = false
)

@Composable
fun NeuralBrainScreen(
    memoryStore: MirahMemoryStore,
    onBack: () -> Unit,
    liveVoiceState: LiveVoiceState = LiveVoiceState.DISCONNECTED,
    selectedPersona: AssistantPersona = AssistantPersona.MIRAH,
    phoneTaskRunning: Boolean = false,
    userSkillsConfigured: Boolean = false,
    recentToolActivityProvider: () -> List<ToolDispatcher.AuditEntry> = { emptyList() },
    reducedMotion: Boolean = false,
    neuralCoreState: NeuralCoreState = NeuralCoreState.resolve(liveVoiceState, phoneTaskRunning, isRecovering = false),
    audioLevel: Float = 0f,
    recoveryStatus: String? = null,
    activityEvents: List<SystemActivityEvent> = emptyList(),
    onClearActivityHistory: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
    val notes by memoryStore.notesFlow.collectAsState()
    val memoryNodes = remember(notes) { NeuralBrainModel.mapMemoryNotes(notes) }

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var selectedNode by remember { mutableStateOf<NeuralMemoryNode?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var draftMemory by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var toolActivity by remember { mutableStateOf(recentToolActivityProvider()) }

    LaunchedEffect(liveVoiceState, phoneTaskRunning) {
        while (true) {
            toolActivity = recentToolActivityProvider()
            delay(1500L)
        }
    }

    val animTime by rememberLifecycleAnimationTime(
        active = !reducedMotion,
        targetFps = if (isDragging) 60 else 36
    )

    val statePrimary = Color(neuralCoreState.primaryHex)
    val stateSecondary = Color(neuralCoreState.secondaryHex)
    val safeAudio = audioLevel.coerceIn(0f, 1f)
    val isActiveWork = neuralCoreState == NeuralCoreState.EXECUTING || neuralCoreState == NeuralCoreState.RECOVERING

    // Organic synaptic arcs spanning both hemispheres + corpus callosum bridges
    val synapticArcs = remember {
        listOf(
            // Left hemisphere curved pathways
            SynapticArc(-0.56f, -0.44f, -0.78f, -0.10f, -0.52f, 0.28f, 0.05f),
            SynapticArc(-0.26f, -0.64f, -0.62f, -0.54f, -0.70f, -0.14f, 0.22f),
            SynapticArc(-0.18f, -0.34f, -0.44f, -0.16f, -0.34f, 0.32f, 0.41f),
            SynapticArc(-0.62f, 0.02f, -0.52f, 0.34f, -0.22f, 0.46f, 0.58f),
            SynapticArc(-0.24f, -0.02f, -0.56f, -0.26f, -0.44f, -0.58f, 0.74f),
            SynapticArc(-0.18f, 0.14f, -0.48f, 0.52f, -0.68f, 0.22f, 0.88f),
            // Right hemisphere curved pathways
            SynapticArc(0.56f, -0.44f, 0.78f, -0.10f, 0.52f, 0.28f, 0.14f),
            SynapticArc(0.26f, -0.64f, 0.62f, -0.54f, 0.70f, -0.14f, 0.33f),
            SynapticArc(0.18f, -0.34f, 0.44f, -0.16f, 0.34f, 0.32f, 0.49f),
            SynapticArc(0.62f, 0.02f, 0.52f, 0.34f, 0.22f, 0.46f, 0.67f),
            SynapticArc(0.24f, -0.02f, 0.56f, -0.26f, 0.44f, -0.58f, 0.82f),
            SynapticArc(0.18f, 0.14f, 0.48f, 0.52f, 0.68f, 0.22f, 0.94f),
            // Corpus callosum inter-hemisphere bridges
            SynapticArc(-0.30f, -0.48f, 0.0f, -0.56f, 0.30f, -0.48f, 0.10f, isBridge = true),
            SynapticArc(-0.36f, -0.16f, 0.0f, -0.24f, 0.36f, -0.16f, 0.44f, isBridge = true),
            SynapticArc(-0.28f, 0.16f, 0.0f, 0.08f, 0.28f, 0.16f, 0.72f, isBridge = true),
            SynapticArc(-0.20f, 0.42f, 0.0f, 0.34f, 0.20f, 0.42f, 0.91f, isBridge = true)
        )
    }

    val mapMemoryOffset: (NeuralMemoryNode, Float, Float, Float, Float, Float) -> Offset =
        { node, cx, cy, unit, px, py ->
            val side = if (node.x >= 0f) 1f else -1f
            val nx = (side * (0.20f + abs(node.x) * 0.48f)).coerceIn(-0.74f, 0.74f)
            val ny = (node.y * 0.58f - 0.04f).coerceIn(-0.62f, 0.50f)
            val depthShift = (node.z * 0.12f)
            Offset(
                x = cx + (nx + px * (0.35f + depthShift)) * unit,
                y = cy + (ny + py * (0.35f + depthShift)) * unit
            )
        }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MirahIconCircleButton(
                        label = "←",
                        size = 44.dp,
                        tint = palette.primary,
                        onClick = onBack
                    )
                    PersonaAvatarBadge(persona = selectedPersona, size = 38.dp)
                    Column {
                        Text(
                            text = "Neural Core",
                            style = JarvisTypography.titleLight.copy(fontSize = 19.sp),
                            color = palette.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statePrimary)
                            )
                            Text(
                                text = neuralCoreState.label,
                                style = JarvisTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.secondary
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(
                            if (memoryEnabled) palette.emerald.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
                            else palette.surfaceElevated
                        )
                        .border(
                            1.2.dp,
                            if (memoryEnabled) palette.emerald.copy(alpha = 0.7f) else palette.divider,
                            RoundedCornerShape(JarvisRadii.pill)
                        )
                        .clickable(role = Role.Switch) {
                            memoryStore.setMemoryEnabled(!memoryEnabled)
                            feedbackMessage = if (!memoryEnabled) "Memory enabled ✓" else "Memory paused"
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (memoryEnabled) "Memory ON" else "Enable",
                        color = if (memoryEnabled) palette.emerald else palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!recoveryStatus.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.lavender.copy(alpha = if (palette.isDark) 0.22f else 0.12f))
                        .border(1.dp, palette.lavender.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = recoveryStatus,
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isActiveWork) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = statePrimary,
                    trackColor = palette.divider
                )
            }

            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val wideLayout = maxWidth >= 600.dp

                val brainStage: @Composable (Modifier) -> Unit = { stageMod ->
                    Box(
                        modifier = stageMod
                            .clip(RoundedCornerShape(JarvisRadii.xl))
                            .background(
                                if (palette.isDark) {
                                    Brush.radialGradient(
                                        listOf(statePrimary.copy(alpha = 0.22f), Color(0xFF0A2044), Color(0xFF06152F))
                                    )
                                } else {
                                    Brush.radialGradient(
                                        listOf(Color.White, Color(0xFFEAF4FF), Color(0xFFEDE8FF))
                                    )
                                }
                            )
                            .border(1.2.dp, palette.glassBorder, RoundedCornerShape(JarvisRadii.xl))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { isDragging = true },
                                    onDragEnd = { isDragging = false },
                                    onDragCancel = { isDragging = false },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        tiltX = (tiltX + dragAmount.x * 0.004f).coerceIn(-0.18f, 0.18f)
                                        tiltY = (tiltY + dragAmount.y * 0.004f).coerceIn(-0.14f, 0.14f)
                                    }
                                )
                            }
                            .pointerInput(memoryNodes, tiltX, tiltY, canvasSize) {
                                detectTapGestures { tap ->
                                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                                    val w = canvasSize.width.toFloat()
                                    val h = canvasSize.height.toFloat()
                                    val unit = minOf(w, h) * 0.42f
                                    var hit: NeuralMemoryNode? = null
                                    var best = 52f
                                    for (node in memoryNodes) {
                                        val pos = mapMemoryOffset(node, w / 2f, h * 0.46f, unit, tiltX, tiltY)
                                        val dist = hypot(tap.x - pos.x, tap.y - pos.y)
                                        if (dist < best) {
                                            best = dist
                                            hit = node
                                        }
                                    }
                                    selectedNode = hit
                                    if (hit != null) selectedTab = 1
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height * 0.46f
                            val unit = minOf(size.width, size.height) * 0.42f
                            val swayX = if (reducedMotion || isDragging) 0f else sin(animTime * 0.7f) * 0.025f
                            val swayY = if (reducedMotion || isDragging) 0f else cos(animTime * 0.55f) * 0.020f
                            val px = tiltX + swayX
                            val py = tiltY + swayY
                            val breath = if (reducedMotion) 1f else 1f + sin(animTime * 1.5f) * 0.026f + safeAudio * 0.07f
                            val u = unit * breath

                            // Ambient holographic aura behind dual hemispheres
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        palette.cyan.copy(alpha = if (palette.isDark) 0.24f else 0.20f),
                                        palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.11f),
                                        palette.lavender.copy(alpha = if (palette.isDark) 0.09f else 0.08f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx + px * u * 0.25f, cy + py * u * 0.25f),
                                    radius = u * 1.18f
                                ),
                                radius = u * 1.18f,
                                center = Offset(cx + px * u * 0.25f, cy + py * u * 0.25f)
                            )

                            // Soft voice-reactive concentric energy ripples
                            if (!reducedMotion && (neuralCoreState == NeuralCoreState.LISTENING || neuralCoreState == NeuralCoreState.SPEAKING || isActiveWork)) {
                                val phase = (animTime * 0.65f) % 1f
                                drawCircle(
                                    color = statePrimary.copy(alpha = (0.30f * (1f - phase)).coerceIn(0f, 0.30f)),
                                    radius = u * (0.86f + phase * 0.38f + safeAudio * 0.08f),
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2.4f)
                                )
                            }

                            val bcx = cx + px * u * 0.30f
                            val bcy = cy + py * u * 0.30f

                            // Delicate glowing brainstem / neural nexus beneath hemispheres
                            val stemPath = Path().apply {
                                moveTo(bcx - u * 0.11f, bcy + u * 0.44f)
                                cubicTo(
                                    bcx - u * 0.09f, bcy + u * 0.66f,
                                    bcx - u * 0.06f, bcy + u * 0.80f,
                                    bcx - u * 0.05f, bcy + u * 0.89f
                                )
                                lineTo(bcx + u * 0.05f, bcy + u * 0.89f)
                                cubicTo(
                                    bcx + u * 0.06f, bcy + u * 0.80f,
                                    bcx + u * 0.09f, bcy + u * 0.66f,
                                    bcx + u * 0.11f, bcy + u * 0.44f
                                )
                                close()
                            }
                            drawPath(
                                path = stemPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        statePrimary.copy(alpha = if (palette.isDark) 0.45f else 0.32f),
                                        palette.lavender.copy(alpha = if (palette.isDark) 0.18f else 0.14f),
                                        Color.Transparent
                                    ),
                                    startY = bcy + u * 0.44f,
                                    endY = bcy + u * 0.90f
                                )
                            )

                            // Draw left & right organic brain hemispheres
                            val leftPath = buildHemispherePath(bcx, bcy, u, side = -1f)
                            val rightPath = buildHemispherePath(bcx, bcy, u, side = 1f)

                            val lobeFillLeft = Brush.radialGradient(
                                colors = if (palette.isDark) {
                                    listOf(
                                        Color(0xFF67E8F9).copy(alpha = 0.42f + safeAudio * 0.18f),
                                        statePrimary.copy(alpha = 0.36f),
                                        Color(0xFF2563EB).copy(alpha = 0.30f),
                                        Color(0xFF7C3AED).copy(alpha = 0.18f)
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.92f),
                                        palette.cyan.copy(alpha = 0.32f + safeAudio * 0.14f),
                                        palette.accent.copy(alpha = 0.28f),
                                        palette.lavender.copy(alpha = 0.20f)
                                    )
                                },
                                center = Offset(bcx - u * 0.34f, bcy - u * 0.18f),
                                radius = u * 0.85f
                            )
                            val lobeFillRight = Brush.radialGradient(
                                colors = if (palette.isDark) {
                                    listOf(
                                        Color(0xFF6EE7B7).copy(alpha = 0.38f + safeAudio * 0.18f),
                                        stateSecondary.copy(alpha = 0.34f),
                                        Color(0xFF0EA5E9).copy(alpha = 0.28f),
                                        Color(0xFF7C3AED).copy(alpha = 0.18f)
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.92f),
                                        palette.emerald.copy(alpha = 0.28f + safeAudio * 0.14f),
                                        palette.accent.copy(alpha = 0.26f),
                                        palette.lavender.copy(alpha = 0.20f)
                                    )
                                },
                                center = Offset(bcx + u * 0.34f, bcy - u * 0.18f),
                                radius = u * 0.85f
                            )

                            drawPath(leftPath, brush = lobeFillLeft)
                            drawPath(rightPath, brush = lobeFillRight)

                            val outlineColor = Brush.linearGradient(
                                colors = listOf(palette.accent, palette.cyan, palette.emerald, palette.lavender)
                            )
                            drawPath(leftPath, brush = outlineColor, style = Stroke(width = 3.0f, join = StrokeJoin.Round))
                            drawPath(rightPath, brush = outlineColor, style = Stroke(width = 3.0f, join = StrokeJoin.Round))

                            // Soft internal folded cortical ridges (gyri & sulci)
                            drawCorticalFolds(
                                bcx = bcx,
                                bcy = bcy,
                                u = u,
                                side = -1f,
                                color = if (palette.isDark) Color(0xFF93C5FD).copy(alpha = 0.42f) else palette.accent.copy(alpha = 0.34f),
                                highlight = if (palette.isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.65f)
                            )
                            drawCorticalFolds(
                                bcx = bcx,
                                bcy = bcy,
                                u = u,
                                side = 1f,
                                color = if (palette.isDark) Color(0xFF6EE7B7).copy(alpha = 0.40f) else palette.emerald.copy(alpha = 0.34f),
                                highlight = if (palette.isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.65f)
                            )

                            // Luminous longitudinal fissure glow
                            drawLine(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        palette.cyan.copy(alpha = if (palette.isDark) 0.72f else 0.50f),
                                        Color.White.copy(alpha = if (palette.isDark) 0.88f else 0.90f),
                                        palette.lavender.copy(alpha = 0.45f),
                                        Color.Transparent
                                    ),
                                    startY = bcy - u * 0.72f,
                                    endY = bcy + u * 0.52f
                                ),
                                start = Offset(bcx, bcy - u * 0.72f),
                                end = Offset(bcx, bcy + u * 0.52f),
                                strokeWidth = 3.2f,
                                cap = StrokeCap.Round
                            )

                            // Curved Bézier synaptic pathways with travelling electrical pulses
                            val pathMeasure = PathMeasure()
                            val pulseSpeed = when {
                                isActiveWork -> 1.25f
                                neuralCoreState == NeuralCoreState.SPEAKING -> 1.05f + safeAudio * 0.6f
                                neuralCoreState == NeuralCoreState.THINKING -> 0.95f
                                neuralCoreState == NeuralCoreState.LISTENING -> 0.75f + safeAudio * 0.4f
                                else -> 0.42f
                            }
                            synapticArcs.forEach { arc ->
                                val p0 = Offset(bcx + arc.x0 * u, bcy + arc.y0 * u)
                                val pc = Offset(bcx + arc.cx * u, bcy + arc.cy * u)
                                val p1 = Offset(bcx + arc.x1 * u, bcy + arc.y1 * u)
                                val curve = Path().apply {
                                    moveTo(p0.x, p0.y)
                                    quadraticTo(pc.x, pc.y, p1.x, p1.y)
                                }
                                val strokeCol = when {
                                    arc.isBridge -> palette.lavender.copy(alpha = if (palette.isDark) 0.55f else 0.42f)
                                    arc.x0 < 0f -> palette.cyan.copy(alpha = if (palette.isDark) 0.55f else 0.45f)
                                    else -> palette.emerald.copy(alpha = if (palette.isDark) 0.52f else 0.42f)
                                }
                                drawPath(curve, color = strokeCol, style = Stroke(width = if (arc.isBridge) 2.2f else 1.8f, cap = StrokeCap.Round))

                                // Terminal glowing synapse buds
                                drawCircle(color = strokeCol.copy(alpha = 0.85f), radius = 3.6f, center = p0)
                                drawCircle(color = strokeCol.copy(alpha = 0.85f), radius = 3.6f, center = p1)

                                if (!reducedMotion) {
                                    pathMeasure.setPath(curve, false)
                                    val len = pathMeasure.length
                                    if (len > 1f) {
                                        val t = ((animTime * pulseSpeed + arc.phase) % 1f)
                                        val pos = pathMeasure.getPosition(len * t)
                                        val pulseGlow = if (arc.isBridge) Color.White else stateSecondary
                                        drawCircle(color = pulseGlow.copy(alpha = 0.42f), radius = 8.5f, center = pos)
                                        drawCircle(color = Color.White, radius = 3.4f, center = pos)
                                    }
                                }
                            }

                            // Real central core heartbeat
                            val coreRadius = u * (0.095f + safeAudio * 0.045f + if (reducedMotion) 0f else sin(animTime * 2.4f) * 0.012f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White, statePrimary.copy(alpha = 0.65f), Color.Transparent),
                                    center = Offset(bcx, bcy - u * 0.06f),
                                    radius = coreRadius * 2.4f
                                ),
                                radius = coreRadius * 2.4f,
                                center = Offset(bcx, bcy - u * 0.06f)
                            )

                            // Tappable real saved memory nodes
                            memoryNodes.forEach { node ->
                                val pos = mapMemoryOffset(node, cx, cy, unit, px, py)
                                val color = Color(node.category.colorHex)
                                val isSelected = selectedNode?.noteId == node.noteId
                                drawCircle(color.copy(alpha = 0.28f), radius = if (isSelected) 20f else 13f, center = pos)
                                drawCircle(color, radius = if (isSelected) 9f else 6.2f, center = pos)
                                drawCircle(Color.White.copy(alpha = 0.9f), radius = if (isSelected) 3.5f else 2.4f, center = pos)
                            }
                        }

                        // Subtle glass disclosure caption
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp, start = 12.dp, end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Drag to tilt · ${notes.size} memory nodes · ${activityEvents.size} live events",
                                color = palette.primary.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Live visual activity indicator · not literal model thoughts",
                                color = palette.muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val liveSystemPanel: @Composable (Modifier) -> Unit = { panelMod ->
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    MirahGlassCard(
                        modifier = panelMod,
                        shape = RoundedCornerShape(JarvisRadii.xl),
                        contentPadding = 14.dp,
                        elevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiveChip("Core State", neuralCoreState.label, statePrimary, Modifier.weight(1f))
                                LiveChip("Voice", liveVoiceState.name.lowercase().replaceFirstChar { it.uppercase() }, palette.cyan, Modifier.weight(1f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PanelTabChip("Activity (${activityEvents.size})", selectedTab == 0, palette.accent, Modifier.weight(1f)) { selectedTab = 0 }
                                PanelTabChip("Memory (${notes.size})", selectedTab == 1, palette.emerald, Modifier.weight(1f)) { selectedTab = 1 }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectedTab == 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Real-time system activity",
                                            color = palette.primary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (activityEvents.isNotEmpty()) {
                                            Text(
                                                text = "Clear History",
                                                color = palette.error,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onClearActivityHistory() }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (activityEvents.isEmpty()) {
                                        Text(
                                            text = "No live operations recorded yet. Real voice sessions, tool actions, confirmations, and recovery events will appear here automatically.",
                                            color = palette.secondary,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp
                                        )
                                    } else {
                                        activityEvents.take(25).forEach { ev ->
                                            val badgeColor = when (ev.status) {
                                                ActivityStatus.COMPLETED -> palette.emerald
                                                ActivityStatus.FAILED -> palette.error
                                                ActivityStatus.RECOVERING -> palette.lavender
                                                ActivityStatus.WAITING_CONFIRMATION -> Color(0xFFD97706)
                                                ActivityStatus.CANCELLED -> palette.muted
                                                ActivityStatus.STARTED -> palette.cyan
                                                ActivityStatus.INFO -> palette.accent
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(palette.surfaceElevated)
                                                    .border(1.dp, badgeColor.copy(alpha = 0.36f), RoundedCornerShape(12.dp))
                                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = "${ev.category.label} · ${ev.title}",
                                                        color = palette.primary,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (ev.detail.isNotBlank()) "${ev.status.label} — ${ev.detail}" else ev.status.label,
                                                        color = badgeColor,
                                                        fontSize = 12.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(Modifier.width(6.dp))
                                                Text(timeFmt.format(Date(ev.timestampMs)), color = palette.muted, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                } else {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LiveChip("Skills Box", if (userSkillsConfigured) "Connected" else "Empty", palette.cyan, Modifier.weight(1f))
                                        LiveChip("Assistant", selectedPersona.displayName, palette.accent, Modifier.weight(1f))
                                    }

                                    if (selectedNode != null) {
                                        val node = selectedNode!!
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(palette.surfaceElevated)
                                                .border(1.2.dp, Color(node.category.colorHex).copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(node.category.label, color = Color(node.category.colorHex), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text(node.text, color = palette.primary, fontSize = 14.sp, lineHeight = 20.sp)
                                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                                Text(
                                                    text = "Close",
                                                    color = palette.secondary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.clickable { selectedNode = null }.padding(vertical = 4.dp)
                                                )
                                                Text(
                                                    text = "Delete",
                                                    color = palette.error,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.clickable {
                                                        memoryStore.deleteNote(node.noteId)
                                                        selectedNode = null
                                                    }.padding(vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = "Saved memory & tool audit",
                                        color = palette.emerald,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (toolActivity.isEmpty() && notes.isEmpty()) {
                                        Text(
                                            text = "No saved memories or tool audit entries yet. Add a note below or run a voice command.",
                                            color = palette.secondary,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp
                                        )
                                    } else {
                                        toolActivity.take(10).forEach { entry ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(palette.surfaceElevated)
                                                    .border(
                                                        1.dp,
                                                        if (entry.ok) palette.emerald.copy(alpha = 0.35f) else palette.error.copy(alpha = 0.35f),
                                                        RoundedCornerShape(12.dp)
                                                    )
                                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(entry.tool, color = palette.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(entry.status, color = if (entry.ok) palette.emerald else palette.error, fontSize = 12.sp)
                                                }
                                                Text(timeFmt.format(Date(entry.timestampMs)), color = palette.muted, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (wideLayout) {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        brainStage(Modifier.weight(1.15f).fillMaxHeight())
                        liveSystemPanel(Modifier.weight(0.85f).fillMaxHeight())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        brainStage(Modifier.fillMaxWidth().weight(0.49f))
                        liveSystemPanel(Modifier.fillMaxWidth().weight(0.51f))
                    }
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage.orEmpty(),
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Frosted glass memory note composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(JarvisRadii.lg))
                    .background(palette.glassSurface)
                    .border(1.2.dp, palette.glassBorder, RoundedCornerShape(JarvisRadii.lg))
                    .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (draftMemory.isEmpty()) {
                        Text("Add real memory note…", color = palette.muted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = draftMemory,
                        onValueChange = { draftMemory = it.take(MemoryPolicy.MAX_NOTE_CHARS); feedbackMessage = null },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.primary, fontSize = 15.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(palette.accent, palette.cyan)))
                        .clickable(role = Role.Button) {
                            when (memoryStore.addNote(draftMemory)) {
                                is MemoryPolicy.SaveResult.Allowed -> {
                                    draftMemory = ""
                                    feedbackMessage = "Saved to Neural Core ✓"
                                }
                                MemoryPolicy.SaveResult.MemoryDisabled ->
                                    feedbackMessage = "Tap Enable above first to turn on memory."
                                MemoryPolicy.SaveResult.Blank ->
                                    feedbackMessage = "Type something first."
                                MemoryPolicy.SaveResult.SensitiveBlocked ->
                                    feedbackMessage = "Blocked: passwords, PINs, OTPs & keys are not saved."
                                MemoryPolicy.SaveResult.LimitReached ->
                                    feedbackMessage = "Limit reached (${MemoryPolicy.MAX_MEMORY_NOTES}). Delete an old node first."
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Add", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Organic sculpted cerebral hemisphere silhouette using smooth cubic-Bézier curves. */
private fun buildHemispherePath(cx: Float, cy: Float, u: Float, side: Float): Path {
    val gap = 0.035f * side
    return Path().apply {
        moveTo(cx + gap * u, cy - 0.66f * u)
        // Frontal crown curve
        cubicTo(
            cx + side * 0.24f * u, cy - 0.80f * u,
            cx + side * 0.54f * u, cy - 0.72f * u,
            cx + side * 0.66f * u, cy - 0.46f * u
        )
        // Upper parietal bulge
        cubicTo(
            cx + side * 0.84f * u, cy - 0.34f * u,
            cx + side * 0.90f * u, cy - 0.08f * u,
            cx + side * 0.80f * u, cy + 0.14f * u
        )
        // Temporal lobe swell
        cubicTo(
            cx + side * 0.86f * u, cy + 0.36f * u,
            cx + side * 0.66f * u, cy + 0.56f * u,
            cx + side * 0.40f * u, cy + 0.52f * u
        )
        // Cerebellar / lower medial return
        cubicTo(
            cx + side * 0.22f * u, cy + 0.60f * u,
            cx + side * 0.08f * u, cy + 0.52f * u,
            cx + gap * u, cy + 0.42f * u
        )
        close()
    }
}

/** Draws smooth folded gyri/sulci ribbon contours inside each hemisphere. */
private fun DrawScope.drawCorticalFolds(
    bcx: Float,
    bcy: Float,
    u: Float,
    side: Float,
    color: Color,
    highlight: Color
) {
    val folds = listOf(
        floatArrayOf(0.14f, -0.54f, 0.40f, -0.64f, 0.58f, -0.44f, 0.40f, -0.34f),
        floatArrayOf(0.16f, -0.26f, 0.44f, -0.42f, 0.72f, -0.18f, 0.52f, -0.04f),
        floatArrayOf(0.14f, 0.00f, 0.36f, -0.18f, 0.62f, 0.04f, 0.44f, 0.22f),
        floatArrayOf(0.18f, 0.26f, 0.38f, 0.08f, 0.66f, 0.28f, 0.42f, 0.42f),
        floatArrayOf(0.56f, -0.46f, 0.76f, -0.30f, 0.74f, 0.02f, 0.56f, 0.14f)
    )
    folds.forEach { f ->
        val path = Path().apply {
            moveTo(bcx + side * f[0] * u, bcy + f[1] * u)
            cubicTo(
                bcx + side * f[2] * u, bcy + f[3] * u,
                bcx + side * f[4] * u, bcy + f[5] * u,
                bcx + side * f[6] * u, bcy + f[7] * u
            )
        }
        drawPath(path, color = highlight, style = Stroke(width = 5.4f, cap = StrokeCap.Round))
        drawPath(path, color = color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
    }
}

@Composable
private fun LiveChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = palette.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PanelTabChip(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(JarvisRadii.pill))
            .background(
                when {
                    selected && palette.isDark -> accent.copy(alpha = 0.28f)
                    selected -> accent.copy(alpha = 0.14f)
                    else -> palette.surfaceElevated
                }
            )
            .border(1.1.dp, if (selected) accent else palette.divider, RoundedCornerShape(JarvisRadii.pill))
            .clickable(role = Role.Tab) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else palette.secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
