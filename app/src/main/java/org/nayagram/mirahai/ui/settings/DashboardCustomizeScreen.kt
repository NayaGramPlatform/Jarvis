package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import org.nayagram.mirahai.data.DashboardLayoutSerializer
import org.nayagram.mirahai.data.DashboardModuleState

@Composable
fun DashboardCustomizeScreen(
    layout: List<DashboardModuleState>,
    onSaveLayout: (List<DashboardModuleState>) -> Unit,
    onBack: () -> Unit
) {
    var items by remember(layout) { mutableStateOf(layout) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF06152B), Color(0xFF030B18))))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("← Back", color = Color(0xFFE0F2FE), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("HOME LAYOUT", color = Color(0xFF7DD3FC), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1F2937))
                    .border(1.dp, Color(0xFF475569), RoundedCornerShape(14.dp))
                    .clickable {
                        val reset = DashboardLayoutSerializer.defaultLayout()
                        items = reset
                        onSaveLayout(reset)
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Reset", color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            "Long-press a card to drag-and-drop reorder, or use ▲ / ▼ buttons. Toggle visibility and compact mode below.",
            color = Color(0xFF94A3B8),
            fontSize = 12.sp
        )

        items.forEachIndexed { index, state ->
            val isDragging = draggingIndex == index
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragDeltaY.roundToInt() else 0) }
                    .shadow(if (isDragging) 12.dp else 0.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isDragging) Color(0xFF0E3360) else Color(0xFF071A34))
                    .border(
                        1.2.dp,
                        if (isDragging) Color(0xFF22D3EE) else Color(0xFF1E3A5F),
                        RoundedCornerShape(18.dp)
                    )
                    .pointerInput(items) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingIndex = index
                                dragDeltaY = 0f
                            },
                            onDragEnd = {
                                draggingIndex = null
                                dragDeltaY = 0f
                                onSaveLayout(items)
                            },
                            onDragCancel = {
                                draggingIndex = null
                                dragDeltaY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragDeltaY += dragAmount.y
                                val current = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                if (dragDeltaY > 140f && current < items.lastIndex) {
                                    items = DashboardLayoutSerializer.moveItem(items, current, current + 1)
                                    draggingIndex = current + 1
                                    dragDeltaY = 0f
                                } else if (dragDeltaY < -140f && current > 0) {
                                    items = DashboardLayoutSerializer.moveItem(items, current, current - 1)
                                    draggingIndex = current - 1
                                    dragDeltaY = 0f
                                }
                            }
                        )
                    }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(state.id.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(state.id.subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                    Switch(
                        checked = state.visible,
                        onCheckedChange = { checked ->
                            val next = items.toMutableList()
                            next[index] = state.copy(visible = checked)
                            items = next
                            onSaveLayout(next)
                        }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallLayoutButton(
                        label = if (state.compact) "Compact: ON" else "Compact: OFF",
                        active = state.compact,
                        modifier = Modifier.weight(1f)
                    ) {
                        val next = items.toMutableList()
                        next[index] = state.copy(compact = !state.compact)
                        items = next
                        onSaveLayout(next)
                    }
                    SmallLayoutButton("▲ Up", index > 0, Modifier.weight(0.55f)) {
                        if (index > 0) {
                            val next = DashboardLayoutSerializer.moveItem(items, index, index - 1)
                            items = next
                            onSaveLayout(next)
                        }
                    }
                    SmallLayoutButton("▼ Down", index < items.lastIndex, Modifier.weight(0.55f)) {
                        if (index < items.lastIndex) {
                            val next = DashboardLayoutSerializer.moveItem(items, index, index + 1)
                            items = next
                            onSaveLayout(next)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SmallLayoutButton(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color(0xFF0C3B66) else Color(0xFF0B203E))
            .border(1.dp, if (active) Color(0xFF22D3EE).copy(alpha = 0.7f) else Color(0xFF334155), RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (active) Color.White else Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
