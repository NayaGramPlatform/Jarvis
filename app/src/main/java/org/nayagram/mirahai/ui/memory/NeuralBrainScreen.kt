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
    reducedMotion: Boolean = false,
    neuralCoreState: NeuralCoreState = NeuralCoreState.resolve(liveVoiceState, phoneTaskRunning, isRecovering = false),
    audioLevel: Float = 0f,
    recoveryStatus: String? = null,
    activityEvents: List<SystemActivityEvent> = emptyList(),
    onClearActivityHistory: () -> Unit = {}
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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Activity, 1 = Memory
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

    val primaryColor = Color(neuralCoreState.primaryColorHex)
    val secondaryColor = Color(neuralCoreState.secondaryColorHex)
    val speedFactor = neuralCoreState.rotationSpeed
    val safeAudio = audioLevel.coerceIn(0f, 1f)
    val isActiveWork = neuralCoreState == NeuralCoreState.EXECUTING || neuralCoreState == NeuralCoreState.RECOVERING

    val effectiveYaw = yawOffset + if (!isDragging && !reducedMotion) animTime * speedFactor else 0f
    val effectivePitch = (pitchOffset + if (reducedMotion) 0f else sin(animTime * 0.42f) * 0.045f).coerceIn(-0.95f, 0.95f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A244D), Color(0xFF041126), Color(0xFF02060E))
                )
            )
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0D2548))
                            .border(1.dp, primaryColor.copy(alpha = 0.55f), CircleShape)
                            .clickable { onBack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("←", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    PersonaAvatarBadge(persona = selectedPersona, size = 38.dp)
                    Column {
                        Text("NEURAL CORE 3D", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(
                            text = neuralCoreState.label.uppercase(),
                            color = primaryColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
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

            // Recovery status banner (only shown when genuinely recovering)
            if (!recoveryStatus.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B).copy(alpha = 0.9f))
                        .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFBBF24)))
                    Text(recoveryStatus, color = Color(0xFFFEF3C7), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Progress bar strictly only when genuinely executing or recovering
            if (isActiveWork) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = primaryColor,
                    trackColor = Color(0xFF0F294A)
                )
            }

            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val wideLayout = maxWidth >= 600.dp

                val brainStage: @Composable (Modifier) -> Unit = { stageMod ->
                    Box(
                        modifier = stageMod
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.radialGradient(
                                    listOf(primaryColor.copy(alpha = 0.18f), Color(0xFF051329), Color(0xFF020712))
                                )
                            )
                            .border(1.2.dp, primaryColor.copy(alpha = 0.38f), RoundedCornerShape(22.dp))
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
                                    if (hit != null) selectedTab = 1
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val scale = minOf(size.width, size.height) * 0.36f
                            val breath = if (reducedMotion) 1f else 1f + sin(animTime * 1.4f) * 0.03f + safeAudio * 0.09f

                            // Soft luminous specular core aura (Royal Blue / Cyan / Emerald / White center)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.24f + safeAudio * 0.22f),
                                        primaryColor.copy(alpha = 0.22f),
                                        secondaryColor.copy(alpha = 0.08f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy),
                                    radius = scale * (0.85f * breath)
                                ),
                                radius = scale * (0.85f * breath),
                                center = Offset(cx, cy)
                            )

                            // Outer cortical rings & audio-reactive energy waves
                            drawCircle(primaryColor.copy(alpha = 0.14f), radius = scale * 1.14f * breath, center = Offset(cx, cy), style = Stroke(1.6f))
                            drawCircle(secondaryColor.copy(alpha = 0.10f), radius = scale * 1.30f, center = Offset(cx, cy), style = Stroke(1.2f))
                            if (!reducedMotion && (neuralCoreState == NeuralCoreState.LISTENING || neuralCoreState == NeuralCoreState.SPEAKING || isActiveWork)) {
                                val waveR = scale * (1.02f + ((animTime * 0.65f) % 0.45f) + safeAudio * 0.12f)
                                val waveAlpha = (0.34f * (1f - ((animTime * 0.65f) % 0.45f) / 0.45f)).coerceIn(0f, 0.34f)
                                drawCircle(secondaryColor.copy(alpha = waveAlpha), radius = waveR, center = Offset(cx, cy), style = Stroke(2.2f))
                            }

                            // Audio-reactive orbital ticks when speaking or listening
                            if (!reducedMotion && safeAudio > 0.02f) {
                                val ringR = scale * 1.18f
                                val tickCount = 24
                                for (k in 0 until tickCount) {
                                    val ang = (k.toFloat() / tickCount) * 2f * PI.toFloat() + animTime * 0.25f
                                    val amp = (0.06f + safeAudio * 0.20f) * abs(sin(ang * 3f + animTime * 5f))
                                    val x0 = cx + cos(ang) * ringR
                                    val y0 = cy + sin(ang) * ringR
                                    val x1 = cx + cos(ang) * (ringR + scale * amp)
                                    val y1 = cy + sin(ang) * (ringR + scale * amp)
                                    drawLine(
                                        color = secondaryColor.copy(alpha = 0.55f),
                                        start = Offset(x0, y0),
                                        end = Offset(x1, y1),
                                        strokeWidth = 2.4f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            val projectedPoints = brainPoints.map { pt ->
                                NeuralBrainModel.project(pt.x, pt.y, pt.z, effectiveYaw, effectivePitch, cx, cy, scale)
                            }

                            // Organic neural pathways with subtle electrical pulses
                            brainEdges.forEach { edge ->
                                val a = projectedPoints[edge.fromIndex]
                                val b = projectedPoints[edge.toIndex]
                                val depthAlpha = ((a.depth + b.depth) * 0.5f + 1.2f).coerceIn(0.16f, 1f)
                                drawLine(
                                    color = primaryColor.copy(alpha = 0.13f + 0.18f * depthAlpha),
                                    start = Offset(a.screenX, a.screenY),
                                    end = Offset(b.screenX, b.screenY),
                                    strokeWidth = 1.15f + depthAlpha * 0.85f,
                                    cap = StrokeCap.Round
                                )
                                if (!reducedMotion && (isActiveWork || neuralCoreState != NeuralCoreState.IDLE || abs(sin(animTime * 1.4f + edge.phase)) > 0.92f)) {
                                    val speed = if (isActiveWork) 1.55f else 0.72f
                                    val t = ((animTime * speed + edge.phase) % 1f)
                                    val px = a.screenX + (b.screenX - a.screenX) * t
                                    val py = a.screenY + (b.screenY - a.screenY) * t
                                    drawCircle(
                                        color = Color(0xFFECFDF5).copy(alpha = 0.68f * depthAlpha),
                                        radius = 2.3f * depthAlpha,
                                        center = Offset(px, py)
                                    )
                                }
                            }

                            // Cortical lattice neurons
                            projectedPoints.forEach { p ->
                                val a = ((p.depth + 1.2f) / 2.2f).coerceIn(0.22f, 1f)
                                drawCircle(
                                    color = primaryColor.copy(alpha = a * 0.82f),
                                    radius = 1.7f + a * 2.1f,
                                    center = Offset(p.screenX, p.screenY)
                                )
                            }

                            // Real saved memory nodes
                            memoryNodes.forEach { node ->
                                val p = NeuralBrainModel.project(node.x, node.y, node.z, effectiveYaw, effectivePitch, cx, cy, scale)
                                val color = Color(node.category.colorHex)
                                val isSelected = selectedNode?.noteId == node.noteId
                                drawCircle(color.copy(alpha = 0.25f), radius = if (isSelected) 22f else 14f, center = Offset(p.screenX, p.screenY))
                                drawCircle(color, radius = if (isSelected) 9.5f else 6.5f, center = Offset(p.screenX, p.screenY))
                            }
                        }

                        // Honest visual disclosure caption
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp, start = 12.dp, end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Drag to rotate · ${notes.size} memory nodes · ${activityEvents.size} live events",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Live visual activity indicator · not literal model thoughts",
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val liveSystemPanel: @Composable (Modifier) -> Unit = { panelMod ->
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                    Column(
                        modifier = panelMod
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF06162D).copy(alpha = 0.94f))
                            .border(1.dp, primaryColor.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Status overview chips
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiveChip("Core State", neuralCoreState.label, primaryColor, Modifier.weight(1f))
                            LiveChip("Voice", liveVoiceState.name.lowercase(), secondaryColor, Modifier.weight(1f))
                        }

                        // Panel tab toggle: Activity | Memory
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PanelTabChip("Activity (${activityEvents.size})", selectedTab == 0, primaryColor, Modifier.weight(1f)) { selectedTab = 0 }
                            PanelTabChip("Memory (${notes.size})", selectedTab == 1, Color(0xFF34D399), Modifier.weight(1f)) { selectedTab = 1 }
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
                                    Text("REAL-TIME SYSTEM ACTIVITY", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                                    if (activityEvents.isNotEmpty()) {
                                        Text(
                                            "Clear History",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clickable { onClearActivityHistory() }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (activityEvents.isEmpty()) {
                                    Text(
                                        "No live operations recorded yet. Real voice sessions, tool actions, confirmations, and recovery events will appear here automatically.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                } else {
                                    activityEvents.take(25).forEach { ev ->
                                        val badgeColor = when (ev.status) {
                                            ActivityStatus.COMPLETED -> Color(0xFF34D399)
                                            ActivityStatus.FAILED -> Color(0xFFF87171)
                                            ActivityStatus.RECOVERING -> Color(0xFFFBBF24)
                                            ActivityStatus.WAITING_CONFIRMATION -> Color(0xFFF59E0B)
                                            ActivityStatus.CANCELLED -> Color(0xFF94A3B8)
                                            ActivityStatus.STARTED -> Color(0xFF38BDF8)
                                            ActivityStatus.INFO -> Color(0xFF60A5FA)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFF0A203F))
                                                .border(1.dp, badgeColor.copy(alpha = 0.36f), RoundedCornerShape(12.dp))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    "${ev.category.label} · ${ev.title}",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (ev.detail.isNotBlank()) "${ev.status.label} — ${ev.detail}" else ev.status.label,
                                                    color = badgeColor,
                                                    fontSize = 11.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(timeFmt.format(Date(ev.timestampMs)), color = Color(0xFF94A3B8), fontSize = 10.sp)
                                        }
                                    }
                                }
                            } else {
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

                                Text("SAVED MEMORY & TOOL AUDIT", color = Color(0xFF6EE7B7), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                                if (toolActivity.isEmpty() && notes.isEmpty()) {
                                    Text(
                                        "No saved memories or tool audit entries yet. Add a note below or run a voice command.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                } else {
                                    toolActivity.take(10).forEach { entry ->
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
                                                Text(entry.tool, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(entry.status, color = if (entry.ok) Color(0xFF6EE7B7) else Color(0xFFFCA5A5), fontSize = 11.sp)
                                            }
                                            Text(timeFmt.format(Date(entry.timestampMs)), color = Color(0xFF94A3B8), fontSize = 10.sp)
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
                        brainStage(Modifier.fillMaxWidth().weight(0.48f))
                        liveSystemPanel(Modifier.fillMaxWidth().weight(0.52f))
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
                                    feedbackMessage = "Saved to Neural Core ✓"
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
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp)
        Text(value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PanelTabChip(label: String, selected: Boolean, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF0A203F))
            .border(1.dp, if (selected) accent.copy(alpha = 0.72f) else Color(0xFF1E3A5F), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFF94A3B8),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
