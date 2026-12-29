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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import org.nayagram.mirahai.data.DashboardLayoutSerializer
import org.nayagram.mirahai.data.DashboardModuleState
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSwitch
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun DashboardCustomizeScreen(
    layout: List<DashboardModuleState>,
    onSaveLayout: (List<DashboardModuleState>) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var items by remember(layout) { mutableStateOf(layout) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MirahSecondaryButton(text = "← Back", onClick = onBack)
                Text(
                    text = "Home Layout",
                    style = JarvisTypography.titleLight.copy(fontSize = 18.sp),
                    color = palette.primary
                )
                MirahSecondaryButton(
                    text = "Reset",
                    onClick = {
                        val reset = DashboardLayoutSerializer.defaultLayout()
                        items = reset
                        onSaveLayout(reset)
                    }
                )
            }

            Text(
                text = "Long-press a card to drag-and-drop reorder, or use ▲ / ▼ buttons. Toggle visibility and compact mode below.",
                style = JarvisTypography.bodyMuted.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = palette.secondary
            )

            items.forEachIndexed { index, state ->
                val isDragging = draggingIndex == index
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 10f else 0f)
                        .offset { IntOffset(0, if (isDragging) dragDeltaY.roundToInt() else 0) }
                        .shadow(if (isDragging) 14.dp else 4.dp, RoundedCornerShape(JarvisRadii.lg))
                        .clip(RoundedCornerShape(JarvisRadii.lg))
                        .background(if (isDragging) palette.surface else palette.glassSurface)
                        .border(
                            width = if (isDragging) 1.5.dp else 1.dp,
                            color = if (isDragging) palette.accent else palette.glassBorder,
                            shape = RoundedCornerShape(JarvisRadii.lg)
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(state.id.title, color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(state.id.subtitle, color = palette.secondary, fontSize = 12.sp)
                        }
                        MirahSwitch(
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
                        LayoutActionButton(
                            label = if (state.compact) "Compact: ON" else "Compact: OFF",
                            active = state.compact,
                            modifier = Modifier.weight(1f)
                        ) {
                            val next = items.toMutableList()
                            next[index] = state.copy(compact = !state.compact)
                            items = next
                            onSaveLayout(next)
                        }
                        LayoutActionButton("▲ Up", index > 0, Modifier.weight(0.55f)) {
                            if (index > 0) {
                                val next = DashboardLayoutSerializer.moveItem(items, index, index - 1)
                                items = next
                                onSaveLayout(next)
                            }
                        }
                        LayoutActionButton("▼ Down", index < items.lastIndex, Modifier.weight(0.55f)) {
                            if (index < items.lastIndex) {
                                val next = DashboardLayoutSerializer.moveItem(items, index, index + 1)
                                items = next
                                onSaveLayout(next)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun LayoutActionButton(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(JarvisRadii.sm))
            .background(if (active) palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f) else palette.surfaceElevated)
            .border(
                1.dp,
                if (active) palette.accent.copy(alpha = 0.65f) else palette.divider,
                RoundedCornerShape(JarvisRadii.sm)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) palette.accent else palette.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
