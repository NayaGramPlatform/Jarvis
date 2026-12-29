package org.nayagram.mirahai.ui.memory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import org.nayagram.mirahai.data.MemoryCategory
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.data.NeuralBrainModel
import org.nayagram.mirahai.data.NeuralMemoryNode
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime
import org.nayagram.mirahai.ui.theme.JarvisTypography

/**
 * Interactive holographic 3D Neural Memory Brain screen built with lightweight
 * pure-math projection on Jetpack Compose Canvas (zero heavy 3D engine).
 * Displays only real opt-in on-device memories from [MirahMemoryStore].
 */
@Composable
fun NeuralBrainScreen(
    memoryStore: MirahMemoryStore,
    onBack: () -> Unit
) {
    val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
    val notes by memoryStore.notesFlow.collectAsState()

    val meshPair = remember { NeuralBrainModel.generateMesh(pointCount = 176) }
    val brainPoints = meshPair.first
    val brainEdges = meshPair.second
    val memoryNodes = remember(notes) { NeuralBrainModel.mapMemoryNotes(notes) }

    val categoryCounts = remember(memoryNodes) {
        MemoryCategory.entries.associateWith { cat -> memoryNodes.count { it.category == cat } }
    }

    var yawOffset by remember { mutableFloatStateOf(0.35f) }
    var pitchOffset by remember { mutableFloatStateOf(0.18f) }
    var isDragging by remember { mutableStateOf(false) }
    var selectedNode by remember { mutableStateOf<NeuralMemoryNode?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var draftMemory by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    // Lifecycle-paused clock: 45 fps while interacting, gentle 30 fps idle to save battery
    val animTime by rememberLifecycleAnimationTime(
        active = true,
        targetFps = if (isDragging) 60 else 36
    )

    val effectiveYaw = yawOffset + if (!isDragging) animTime * 0.24f else 0f
    val effectivePitch = (pitchOffset + sin(animTime * 0.45f) * 0.05f).coerceIn(-0.95f, 0.95f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF071B36),
                        Color(0xFF030C1A),
                        Color(0xFF01050C)
                    )
                )
            )
            .safeDrawingPadding()
            .imePadding()
    ) {
        // Subtle robotic background grid + corner brackets
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val step = 64f
            val gridColor = Color(0xFF22D3EE).copy(alpha = 0.045f)
            var x = 0f
            while (x < w) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f)
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
                y += step
            }
            val bLen = 28f
            val pad = 18f
            val bc = Color(0xFF22D3EE).copy(alpha = 0.35f)
            drawLine(bc, Offset(pad, pad), Offset(pad + bLen, pad), 1.8f, StrokeCap.Round)
            drawLine(bc, Offset(pad, pad), Offset(pad, pad + bLen), 1.8f, StrokeCap.Round)
            drawLine(bc, Offset(w - pad, pad), Offset(w - pad - bLen, pad), 1.8f, StrokeCap.Round)
            drawLine(bc, Offset(w - pad, pad), Offset(w - pad, pad + bLen), 1.8f, StrokeCap.Round)
        }

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Top HUD Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0A1D36).copy(alpha = 0.88f))
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.48f), CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onBack
                            )
                            .semantics { contentDescription = "Back to Home" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("←", color = Color(0xFF22D3EE), fontSize = 18.sp)
                    }
                    Column {
                        Text(
                            text = "NEURAL MEMORY",
                            style = JarvisTypography.statusMono.copy(
                                fontSize = 13.sp,
                                letterSpacing = 2.0.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFFEFF6FF)
                        )
                        Text(
                            text = if (memoryEnabled) "${notes.size} saved · on-device" else "paused · opt-in off",
                            style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.9.sp),
                            color = if (memoryEnabled) Color(0xFF22D3EE) else Color(0xFFFBBF24)
                        )
                    }
                }

                // Opt-in toggle pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (memoryEnabled) Color(0xFF082F49) else Color(0xFF2B1C07)
                        )
                        .border(
                            1.dp,
                            if (memoryEnabled) Color(0xFF22D3EE).copy(alpha = 0.7f) else Color(0xFFFBBF24).copy(alpha = 0.7f),
                            RoundedCornerShape(999.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            memoryStore.setMemoryEnabled(!memoryEnabled)
                            feedbackMessage = null
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (memoryEnabled) "MEMORY ON" else "ENABLE",
                        style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.0.sp),
                        color = if (memoryEnabled) Color(0xFF67E8F9) else Color(0xFFFDE68A)
                    )
                }
            }

            // Interactive 3D Holographic Brain Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isDragging = true },
                                onDragEnd = { isDragging = false },
                                onDragCancel = { isDragging = false },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    yawOffset += dragAmount.x * 0.0085f
                                    pitchOffset = (pitchOffset + dragAmount.y * 0.0065f).coerceIn(-0.85f, 0.85f)
                                }
                            )
                        }
                        .pointerInput(memoryNodes, effectiveYaw, effectivePitch, canvasSize) {
                            detectTapGestures { tapOffset ->
                                if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                                val cx = canvasSize.width / 2f
                                val cy = canvasSize.height * 0.48f
                                val radiusPx = minOf(canvasSize.width, canvasSize.height) * 0.36f
                                var best: NeuralMemoryNode? = null
                                var bestDist = 48f
                                for (node in memoryNodes) {
                                    val pr = NeuralBrainModel.project(
                                        node.x, node.y, node.z,
                                        effectiveYaw, effectivePitch,
                                        radiusPx, cx, cy
                                    )
                                    val d = hypot(tapOffset.x - pr.screenX, tapOffset.y - pr.screenY)
                                    if (d < bestDist) {
                                        bestDist = d
                                        best = node
                                    }
                                }
                                selectedNode = best
                            }
                        }
                ) {
                    val cx = size.width / 2f
                    val cy = size.height * 0.48f
                    val radiusPx = size.minDimension * 0.36f

                    // Atmospheric holographic brain halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF0EA5E9).copy(alpha = 0.24f),
                                Color(0xFF1D4ED8).copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = radiusPx * 1.45f
                        ),
                        radius = radiusPx * 1.45f,
                        center = Offset(cx, cy)
                    )

                    // Outer holographic scanner reticle ring
                    drawCircle(
                        color = Color(0xFF22D3EE).copy(alpha = 0.15f),
                        radius = radiusPx * 1.18f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2f)
                    )
                    drawArc(
                        color = Color(0xFF22D3EE).copy(alpha = 0.45f),
                        startAngle = (animTime * 28f) % 360f,
                        sweepAngle = 52f,
                        useCenter = false,
                        topLeft = Offset(cx - radiusPx * 1.18f, cy - radiusPx * 1.18f),
                        size = androidx.compose.ui.geometry.Size(radiusPx * 2.36f, radiusPx * 2.36f),
                        style = Stroke(width = 2.0f, cap = StrokeCap.Round)
                    )

                    // Project all brain lattice points
                    val projected = brainPoints.map { pt ->
                        NeuralBrainModel.project(
                            pt.x, pt.y, pt.z,
                            effectiveYaw, effectivePitch,
                            radiusPx, cx, cy
                        )
                    }

                    // Draw synaptic fiber links with animated electric pulse
                    for (edge in brainEdges) {
                        val a = projected[edge.fromIndex]
                        val b = projected[edge.toIndex]
                        val avgDepth = ((a.depth + b.depth) * 0.5f + 1f) * 0.5f
                        val pulse = ((sin(animTime * 2.4f + edge.phase) + 1f) * 0.5f)
                        val lineAlpha = (0.08f + avgDepth * 0.24f + pulse * 0.08f).coerceIn(0.05f, 0.45f)
                        drawLine(
                            color = Color(0xFF38BDF8).copy(alpha = lineAlpha),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = if (avgDepth > 0.65f) 1.35f else 0.9f
                        )
                        // Occasional glowing impulse traveling along edge
                        if (pulse > 0.88f) {
                            val t = ((animTime * 0.9f + edge.phase) % 1f)
                            val px = a.screenX + (b.screenX - a.screenX) * t
                            val py = a.screenY + (b.screenY - a.screenY) * t
                            drawCircle(
                                color = Color(0xFFE0F2FE).copy(alpha = 0.72f * avgDepth),
                                radius = 2.0f,
                                center = Offset(px, py)
                            )
                        }
                    }

                    // Depth-sorted lattice dots
                    val sortedIndices = projected.indices.sortedBy { projected[it].depth }
                    for (idx in sortedIndices) {
                        val pt = projected[idx]
                        val normDepth = ((pt.depth + 1f) * 0.5f).coerceIn(0f, 1f)
                        val dotR = (1.6f + normDepth * 2.3f) * pt.perspective
                        val dotAlpha = (0.20f + normDepth * 0.72f).coerceIn(0.14f, 0.94f)
                        drawCircle(
                            color = Color(0xFF22D3EE).copy(alpha = dotAlpha * 0.35f),
                            radius = dotR * 2.0f,
                            center = Offset(pt.screenX, pt.screenY)
                        )
                        drawCircle(
                            color = Color(0xFFBAE6FD).copy(alpha = dotAlpha),
                            radius = dotR * 0.68f,
                            center = Offset(pt.screenX, pt.screenY)
                        )
                    }

                    // Draw real saved memory nodes with glowing halos
                    val sortedNodes = memoryNodes.map { node ->
                        node to NeuralBrainModel.project(
                            node.x, node.y, node.z,
                            effectiveYaw, effectivePitch,
                            radiusPx, cx, cy
                        )
                    }.sortedBy { it.second.depth }

                    for ((node, pr) in sortedNodes) {
                        val nodeColor = Color(node.category.colorHex)
                        val isSelected = selectedNode?.noteId == node.noteId
                        val pulseBoost = 1f + sin(animTime * 3.5f + abs(node.x) * 6f) * 0.14f
                        val r = (if (isSelected) 9.5f else 6.2f) * pulseBoost * pr.perspective
                        drawCircle(
                            color = nodeColor.copy(alpha = if (isSelected) 0.55f else 0.32f),
                            radius = r * 2.1f,
                            center = Offset(pr.screenX, pr.screenY)
                        )
                        drawCircle(
                            color = nodeColor,
                            radius = r * 0.85f,
                            center = Offset(pr.screenX, pr.screenY)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = r * 0.35f,
                            center = Offset(pr.screenX, pr.screenY)
                        )
                    }
                }

                // Category Legend floating top-left
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF061529).copy(alpha = 0.78f))
                        .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorHex))
                            )
                            Text(
                                text = "${cat.label}  ${categoryCounts[cat] ?: 0}",
                                style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                // Subtle hint top-right
                Text(
                    text = "DRAG TO ORBIT",
                    style = JarvisTypography.statusMono.copy(fontSize = 8.sp, letterSpacing = 1.1.sp),
                    color = Color(0xFF7DD3FC).copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 16.dp)
                )

                // Empty/off state helper caption (honest, no fake nodes)
                if (notes.isEmpty()) {
                    Text(
                        text = if (memoryEnabled) {
                            "No saved memories yet. Add a note below to light up a node."
                        } else {
                            "Memory is opt-in and off. Tap ENABLE to save notes locally."
                        },
                        style = JarvisTypography.bodyLight.copy(fontSize = 12.sp),
                        color = Color(0xFF94A3B8),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF041122).copy(alpha = 0.78f))
                            .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Selected Memory Node inspection card
            AnimatedVisibility(
                visible = selectedNode != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val node = selectedNode
                if (node != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF071A33).copy(alpha = 0.94f))
                            .border(1.dp, Color(node.category.colorHex).copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = node.category.label.uppercase(),
                            style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.4.sp),
                            color = Color(node.category.colorHex)
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = node.text,
                            color = Color(0xFFEFF6FF),
                            fontSize = 14.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0E2747))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { selectedNode = null }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Close", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF33111A))
                                    .border(1.dp, Color(0xFFF87171).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        memoryStore.deleteNote(node.noteId)
                                        selectedNode = null
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Delete", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage.orEmpty(),
                    style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                    color = Color(0xFFFBBF24),
                    modifier = Modifier.padding(bottom = 6.dp, start = 4.dp)
                )
            }

            // Bottom memory composer bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF061529).copy(alpha = 0.92f))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (draftMemory.isEmpty()) {
                        Text(
                            text = "Type a memory to remember...",
                            color = Color(0xFF64748B),
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = draftMemory,
                        onValueChange = {
                            draftMemory = it.take(MemoryPolicy.MAX_NOTE_CHARS)
                            feedbackMessage = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFFEFF6FF), fontSize = 13.sp),
                        cursorBrush = SolidColor(Color(0xFF22D3EE)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF2563EB), Color(0xFF06B6D4))
                            )
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            when (val res = memoryStore.addNote(draftMemory)) {
                                is MemoryPolicy.SaveResult.Allowed -> {
                                    draftMemory = ""
                                    feedbackMessage = "Saved to Neural Brain."
                                }
                                MemoryPolicy.SaveResult.MemoryDisabled ->
                                    feedbackMessage = "Tap ENABLE above first to turn on memory."
                                MemoryPolicy.SaveResult.Blank ->
                                    feedbackMessage = "Type something short first."
                                MemoryPolicy.SaveResult.SensitiveBlocked ->
                                    feedbackMessage = "Blocked: passwords, PINs, OTPs & keys are not saved."
                                MemoryPolicy.SaveResult.LimitReached ->
                                    feedbackMessage = "Limit reached (${MemoryPolicy.MAX_MEMORY_NOTES}). Delete an old node first."
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text("+ Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
