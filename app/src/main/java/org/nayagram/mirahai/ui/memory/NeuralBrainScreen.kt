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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryCategory
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.data.NeuralBrainModel
import org.nayagram.mirahai.data.NeuralMemoryNode
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.tools.ToolDispatcher
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.motion.rememberLifecycleAnimationTime

@Composable
fun NeuralBrainScreen(
    memoryStore: MirahMemoryStore,
    onBack: () -> Unit,
    liveVoiceState: LiveVoiceState = LiveVoiceState.DISCONNECTED,
    selectedPersona: AssistantPersona = AssistantPersona.MIRAH,
    phoneTaskRunning: Boolean = false,
    userSkillsConfigured: Boolean = false,
    recentToolActivityProvider: () -> List<ToolDispatcher.AuditEntry> = { emptyList() },
    reducedMotion: Boolean = false
) {
    val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
    val notes by memoryStore.notesFlow.collectAsState()

    val (brainPoints, brainEdges) = remember { NeuralBrainModel.generateMesh(pointCount = 196) }
    val memoryNodes = remember(notes) { NeuralBrainModel.mapMemoryNotes(notes) }

    var yawOffset by remember { mutableFloatStateOf(0.35f) }
    var pitchOffset by remember { mutableFloatStateOf(0.18f) }
    var isDragging by remember { mutableStateOf(false) }
    var selectedNode by remember { mutableStateOf<NeuralMemoryNode?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var draftMemory by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var toolActivity by remember { mutableStateOf(recentToolActivityProvider()) }

    // Poll real in-memory audit snapshot gently while screen is visible (no fabricated events!)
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
    val speedFactor = when {
        phoneTaskRunning -> 0.52f
        liveVoiceState == LiveVoiceState.THINKING -> 0.65f
        liveVoiceState == LiveVoiceState.SPEAKING -> 0.42f
        liveVoiceState == LiveVoiceState.LISTENING -> 0.34f
        else -> 0.18f
    }
    val pulseAccent = when {
        phoneTaskRunning -> Color(0xFFFBBF24)
        liveVoiceState == LiveVoiceState.LISTENING -> Color(0xFF10B981)
        liveVoiceState == LiveVoiceState.THINKING -> Color(0xFFA855F7)
        liveVoiceState == LiveVoiceState.SPEAKING -> Color(0xFF22D3EE)
        liveVoiceState == LiveVoiceState.ERROR -> Color(0xFFF87171)
        else -> Color(0xFF38BDF8)
    }

    val effectiveYaw = yawOffset + if (!isDragging && !reducedMotion) animTime * speedFactor else 0f
    val effectivePitch = (pitchOffset + if (reducedMotion) 0f else sin(animTime * 0.45f) * 0.05f).coerceIn(-0.95f, 0.95f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF092248), Color(0xFF041024), Color(0xFF02060E))
                )
            )
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0D2548))
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.5f), CircleShape)
                            .clickable { onBack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("←", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    PersonaAvatarBadge(persona = selectedPersona, size = 38.dp)
                    Column {
                        Text("NEURAL BRAIN 3D", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(
                            text = if (phoneTaskRunning) "EXECUTING REAL TASK" else liveVoiceState.name,
                            color = pulseAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (memoryEnabled) Color(0xFF064E3B) else Color(0xFF1E293B))
                        .border(1.dp, if (memoryEnabled) Color(0xFF34D399) else Color(0xFF64748B), RoundedCornerShape(14.dp))
                        .clickable { memoryStore.setMemoryEnabled(!memoryEnabled) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (memoryEnabled) "MEM ON" else "ENABLE",
                        color = if (memoryEnabled) Color(0xFF6EE7B7) else Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Responsive Split: Side-by-side on wide screens, stacked 3D Brain + Live System Panel on narrow phones
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val wideLayout = maxWidth >= 600.dp

                val brainStage: @Composable (Modifier) -> Unit = { stageMod ->
                    Box(
                        modifier = stageMod
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.radialGradient(
                                    listOf(pulseAccent.copy(alpha = 0.14f), Color(0xFF041022), Color(0xFF020712))
                                )
                            )
                            .border(1.2.dp, pulseAccent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { isDragging = true },
                                    onDragEnd = { isDragging = false },
                                    onDragCancel = { isDragging = false },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        yawOffset += dragAmount.x * 0.008f
                                        pitchOffset = (pitchOffset + dragAmount.y * 0.006f).coerceIn(-0.9f, 0.9f)
                                    }
                                )
                            }
                            .pointerInput(memoryNodes, effectiveYaw, effectivePitch, canvasSize) {
                                detectTapGestures { tap ->
                                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                                    val w = canvasSize.width.toFloat()
                                    val h = canvasSize.height.toFloat()
                                    val scale = minOf(w, h) * 0.36f
                                    var hit: NeuralMemoryNode? = null
                                    var best = 48f
                                    for (node in memoryNodes) {
                                        val proj = NeuralBrainModel.project(node.x, node.y, node.z, effectiveYaw, effectivePitch, w / 2f, h / 2f, scale)
                                        val dist = hypot(tap.x - proj.screenX, tap.y - proj.screenY)
                                        if (dist < best) {
                                            best = dist
                                            hit = node
                                        }
                                    }
                                    selectedNode = hit
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val scale = minOf(size.width, size.height) * 0.36f

                            // Outer cortical rings
                            drawCircle(pulseAccent.copy(alpha = 0.10f), radius = scale * 1.18f, center = Offset(cx, cy), style = Stroke(1.5f))
                            drawCircle(Color(0xFF10B981).copy(alpha = 0.08f), radius = scale * 1.32f, center = Offset(cx, cy), style = Stroke(1.2f))

                            val projectedPoints = brainPoints.map { pt ->
                                NeuralBrainModel.project(pt.x, pt.y, pt.z, effectiveYaw, effectivePitch, cx, cy, scale)
                            }

                            // Synaptic pathways with traveling energy pulses
                            brainEdges.forEach { edge ->
                                val a = projectedPoints[edge.fromIndex]
                                val b = projectedPoints[edge.toIndex]
                                val depthAlpha = ((a.depth + b.depth) * 0.5f + 1.2f).coerceIn(0.18f, 1f)
                                val baseAlpha = (0.14f + 0.18f * depthAlpha)
                                drawLine(
                                    color = pulseAccent.copy(alpha = baseAlpha),
                                    start = Offset(a.screenX, a.screenY),
                                    end = Offset(b.screenX, b.screenY),
                                    strokeWidth = 1.2f + depthAlpha * 0.9f,
                                    cap = StrokeCap.Round
                                )
                                if (!reducedMotion && (phoneTaskRunning || liveVoiceState != LiveVoiceState.DISCONNECTED || abs(sin(animTime * 1.4f + edge.phase)) > 0.92f)) {
                                    val t = ((animTime * (if (phoneTaskRunning) 1.5f else 0.7f) + edge.phase) % 1f)
                                    val px = a.screenX + (b.screenX - a.screenX) * t
                                    val py = a.screenY + (b.screenY - a.screenY) * t
                                    drawCircle(
                                        color = Color(0xFF6EE7B7).copy(alpha = 0.65f * depthAlpha),
                                        radius = 2.4f * depthAlpha,
                                        center = Offset(px, py)
                                    )
                                }
                            }

                            // Cortical lattice neurons
                            projectedPoints.forEach { p ->
                                val a = ((p.depth + 1.2f) / 2.2f).coerceIn(0.22f, 1f)
                                drawCircle(
                                    color = pulseAccent.copy(alpha = a * 0.85f),
                                    radius = 1.8f + a * 2.2f,
                                    center = Offset(p.screenX, p.screenY)
                                )
                            }

                            // Real saved memory nodes inside brain volume
                            memoryNodes.forEach { node ->
                                val p = NeuralBrainModel.project(node.x, node.y, node.z, effectiveYaw, effectivePitch, cx, cy, scale)
                                val color = Color(node.category.colorHex)
                                val isSelected = selectedNode?.noteId == node.noteId
                                drawCircle(color.copy(alpha = 0.25f), radius = if (isSelected) 22f else 14f, center = Offset(p.screenX, p.screenY))
                                drawCircle(color, radius = if (isSelected) 9.5f else 6.5f, center = Offset(p.screenX, p.screenY))
                            }
                        }

                        Text(
                            text = "Drag to rotate · ${notes.size} real memory nodes",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                        )
                    }
                }

                val liveSystemPanel: @Composable (Modifier) -> Unit = { panelMod ->
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    Column(
                        modifier = panelMod
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF06162D).copy(alpha = 0.94f))
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.32f), RoundedCornerShape(22.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("LIVE SYSTEM CONNECTIONS", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiveChip("Voice", liveVoiceState.name.lowercase(), pulseAccent, Modifier.weight(1f))
                            LiveChip("Memory", if (memoryEnabled) "${notes.size} active" else "Paused", if (memoryEnabled) Color(0xFF34D399) else Color(0xFF94A3B8), Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiveChip("Skills Box", if (userSkillsConfigured) "Connected" else "Empty", if (userSkillsConfigured) Color(0xFF22D3EE) else Color(0xFFFBBF24), Modifier.weight(1f))
                            LiveChip("Character", selectedPersona.displayName, Color(0xFF60A5FA), Modifier.weight(1f))
                        }

                        if (selectedNode != null) {
                            val node = selectedNode!!
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF0C2447))
                                    .border(1.dp, Color(node.category.colorHex).copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(node.category.label.uppercase(), color = Color(node.category.colorHex), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(node.text, color = Color.White, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        "Close",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { selectedNode = null }.padding(vertical = 4.dp)
                                    )
                                    Text(
                                        "Delete",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            memoryStore.deleteNote(node.noteId)
                                            selectedNode = null
                                        }.padding(vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Text("REAL SYSTEM ACTION FEED", color = Color(0xFF6EE7B7), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                        if (toolActivity.isEmpty()) {
                            Text(
                                "এখনো কোনো লাইভ সিস্টেম টুল রান হয়নি। ভয়েস বা অ্যাকশন কমান্ড দিলে এখানে আসল কার্যকর লগ দেখা যাবে।",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        } else {
                            toolActivity.take(12).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0A203F))
                                        .border(1.dp, if (entry.ok) Color(0xFF10B981).copy(alpha = 0.35f) else Color(0xFFF87171).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.tool, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(entry.status, color = if (entry.ok) Color(0xFF6EE7B7) else Color(0xFFFCA5A5), fontSize = 11.sp)
                                    }
                                    Text(timeFmt.format(Date(entry.timestampMs)), color = Color(0xFF94A3B8), fontSize = 11.sp)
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
                        brainStage(Modifier.fillMaxWidth().weight(0.52f))
                        liveSystemPanel(Modifier.fillMaxWidth().weight(0.48f))
                    }
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage.orEmpty(),
                    color = Color(0xFFFBBF24),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Add Real Memory Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF061529))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (draftMemory.isEmpty()) {
                        Text("Add real memory note...", color = Color(0xFF64748B), fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = draftMemory,
                        onValueChange = { draftMemory = it.take(MemoryPolicy.MAX_NOTE_CHARS); feedbackMessage = null },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFFEFF6FF), fontSize = 14.sp),
                        cursorBrush = SolidColor(Color(0xFF22D3EE)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF06B6D4))))
                        .clickable {
                            when (memoryStore.addNote(draftMemory)) {
                                is MemoryPolicy.SaveResult.Allowed -> {
                                    draftMemory = ""
                                    feedbackMessage = "Saved to Neural Brain ✓"
                                }
                                MemoryPolicy.SaveResult.MemoryDisabled ->
                                    feedbackMessage = "Tap ENABLE above first to turn on memory."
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

@Composable
private fun LiveChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A203F))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp)
        Text(value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
