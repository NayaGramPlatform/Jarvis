package org.nayagram.mirahai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.CursorControlEngine
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import kotlin.math.roundToInt

/**
 * Non-blocking, lifecycle-aware in-app AI + Human Action Cursor.
 * - Keeps the crisp frosted light glass badge (zero black box backgrounds).
 * - When Manual Cursor Mode is enabled, lets the user drag the pointer to immediately
 *   pause AI and take over control, with clear Resume AI and Stop buttons.
 */
@Composable
fun AiActionCursorOverlay(
    event: ActionCursorEvent,
    enabled: Boolean,
    reducedMotion: Boolean,
    onAutoDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    controlState: CursorControlEngine.CursorControlState = CursorControlEngine.CursorControlState(),
    onUserTakeover: (Float, Float) -> Unit = { _, _ -> },
    onResumeAi: () -> Unit = {},
    onStopAutomation: () -> Unit = {}
) {
    val manualVisible = controlState.manualModeEnabled && enabled
    val aiVisible = enabled && !reducedMotion && event.state != CursorState.IDLE
    val visible = manualVisible || aiVisible

    val xAnim = remember { Animatable(0.5f) }
    val yAnim = remember { Animatable(0.58f) }
    val trailFromX = remember { Animatable(0.5f) }
    val trailFromY = remember { Animatable(0.58f) }
    val ripple = remember { Animatable(0f) }

    LaunchedEffect(
        event.actionId,
        event.state,
        event.normalizedX,
        event.normalizedY,
        controlState.manualModeEnabled,
        controlState.pointerNormX,
        controlState.pointerNormY,
        visible
    ) {
        if (!visible) return@LaunchedEffect
        if (controlState.manualModeEnabled) {
            xAnim.snapTo(controlState.pointerNormX.coerceIn(0.05f, 0.95f))
            yAnim.snapTo(controlState.pointerNormY.coerceIn(0.08f, 0.90f))
            return@LaunchedEffect
        }
        val targetX = event.normalizedX.coerceIn(0.08f, 0.90f)
        val targetY = event.normalizedY.coerceIn(0.10f, 0.88f)
        trailFromX.snapTo(xAnim.value)
        trailFromY.snapTo(yAnim.value)
        launch { xAnim.animateTo(targetX, tween(280, easing = FastOutSlowInEasing)) }
        launch { yAnim.animateTo(targetY, tween(280, easing = FastOutSlowInEasing)) }
        if (event.state == CursorState.CLICKING || event.state == CursorState.COMPLETED) {
            ripple.snapTo(0.04f)
            ripple.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        if (event.state.isTerminal) {
            delay(
                when (event.state) {
                    CursorState.COMPLETED -> 950L
                    CursorState.FAILED -> 850L
                    else -> 750L
                }
            )
            onAutoDismiss()
        }
    }

    val isUserOwner = controlState.manualModeEnabled ||
        controlState.owner == CursorControlEngine.ControlOwner.USER
    val accent = when {
        isUserOwner -> Color(0xFF10B981) // Emerald for Human control
        event.state == CursorState.COMPLETED -> Color(0xFF10B981)
        event.state == CursorState.FAILED -> Color(0xFFEF4444)
        event.state == CursorState.WAITING -> Color(0xFFF59E0B)
        event.state == CursorState.CANCELLED -> Color(0xFF94A3B8)
        else -> Color(0xFF06B6D4) // Neon Cyan for AI control
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(240)),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val cx = xAnim.value * widthPx
            val cy = yAnim.value * heightPx
            val sx = trailFromX.value * widthPx
            val sy = trailFromY.value * heightPx

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (!isUserOwner && (sx != cx || sy != cy)) {
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, accent.copy(alpha = 0.45f)),
                            start = Offset(sx, sy),
                            end = Offset(cx, cy)
                        ),
                        start = Offset(sx, sy),
                        end = Offset(cx, cy),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                val rp = ripple.value
                if (!isUserOwner && rp in 0.01f..0.99f) {
                    drawCircle(
                        color = accent.copy(alpha = (1f - rp) * 0.72f),
                        radius = (8f + rp * 28f).dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                }

                val scale = 1.08.dp.toPx()
                val path = Path().apply {
                    moveTo(cx, cy)
                    lineTo(cx, cy + 23f * scale)
                    lineTo(cx + 6.2f * scale, cy + 17.6f * scale)
                    lineTo(cx + 10.6f * scale, cy + 26.0f * scale)
                    lineTo(cx + 14.0f * scale, cy + 24.3f * scale)
                    lineTo(cx + 9.6f * scale, cy + 15.8f * scale)
                    lineTo(cx + 17.6f * scale, cy + 15.3f * scale)
                    close()
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = if (isUserOwner) listOf(Color(0xFF059669), accent)
                        else listOf(Color(0xFF2563EB), accent),
                        start = Offset(cx, cy),
                        end = Offset(cx + 18f * scale, cy + 25f * scale)
                    )
                )
                drawPath(
                    path = path,
                    color = Color.White,
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }

            // Draggable touch handle when Manual Cursor Mode is enabled
            if (manualVisible) {
                val handleSizePx = with(density) { 48.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (cx - handleSizePx * 0.25f).roundToInt(),
                                (cy - handleSizePx * 0.25f).roundToInt()
                            )
                        }
                        .size(48.dp)
                        .pointerInput(widthPx, heightPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val nextX = ((xAnim.value * widthPx) + dragAmount.x) / widthPx.coerceAtLeast(1f)
                                val nextY = ((yAnim.value * heightPx) + dragAmount.y) / heightPx.coerceAtLeast(1f)
                                onUserTakeover(nextX, nextY)
                            }
                        }
                )
            }

            // Compact frosted light glass status pill beside pointer tip (NO dark background!)
            val badgeText = when {
                isUserOwner -> "You control"
                event.state == CursorState.PREPARING -> event.targetDescription.ifBlank { "Preparing…" }
                event.state == CursorState.MOVING || event.state == CursorState.HOVERING -> event.targetDescription.ifBlank { event.actionType }
                event.state == CursorState.CLICKING -> event.targetDescription.ifBlank { "Click" }
                event.state == CursorState.EXECUTING -> event.targetDescription.ifBlank { "Running…" }
                event.state == CursorState.WAITING -> "Confirm required"
                event.state == CursorState.COMPLETED -> event.targetDescription.ifBlank { "Completed" }
                event.state == CursorState.FAILED -> "Failed"
                event.state == CursorState.CANCELLED -> "Cancelled"
                else -> ""
            }
            if (badgeText.isNotBlank()) {
                val pillX = (cx + with(density) { 18.dp.toPx() })
                    .coerceAtMost((widthPx - with(density) { 164.dp.toPx() }).coerceAtLeast(12f))
                val pillY = (cy + with(density) { 22.dp.toPx() })
                    .coerceAtMost((heightPx - with(density) { 42.dp.toPx() }).coerceAtLeast(12f))
                val labelTextColor = when {
                    isUserOwner -> Color(0xFF047857)
                    event.state == CursorState.FAILED -> Color(0xFFDC2626)
                    event.state == CursorState.COMPLETED -> Color(0xFF047857)
                    event.state == CursorState.WAITING -> Color(0xFFB45309)
                    else -> Color(0xFF0F172A)
                }
                Row(
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(Color(0xDCFFFFFF))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(JarvisRadii.pill))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = badgeText,
                        color = labelTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Sleek top takeover bar when Manual Cursor Mode is active
            if (manualVisible) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 60.dp)
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(Color(0xE6FFFFFF))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(JarvisRadii.pill))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                    Text(
                        text = "You control",
                        color = Color(0xFF0F172A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Resume AI",
                        color = Color(0xFF2563EB),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0x1A2563EB))
                            .clickable(role = Role.Button, onClick = onResumeAi)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "Stop",
                        color = Color(0xFFDC2626),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0x1ADC2626))
                            .clickable(role = Role.Button, onClick = onStopAutomation)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
