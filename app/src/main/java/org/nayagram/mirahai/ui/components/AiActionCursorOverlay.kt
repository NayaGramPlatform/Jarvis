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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import kotlin.math.roundToInt

/**
 * Non-blocking, lifecycle-aware in-app AI Action Cursor rendered strictly from
 * real [ActionCursorEvent] updates. Includes smooth Royal Blue / Neon Cyan /
 * Emerald pointer movement, subtle trail, click ripple, and concise label badge.
 */
@Composable
fun AiActionCursorOverlay(
    event: ActionCursorEvent,
    enabled: Boolean,
    reducedMotion: Boolean,
    onAutoDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = enabled && !reducedMotion && event.state != CursorState.IDLE
    val xAnim = remember { Animatable(0.5f) }
    val yAnim = remember { Animatable(0.58f) }
    val trailFromX = remember { Animatable(0.5f) }
    val trailFromY = remember { Animatable(0.58f) }
    val ripple = remember { Animatable(0f) }

    LaunchedEffect(event.actionId, event.state, event.normalizedX, event.normalizedY, visible) {
        if (!visible) return@LaunchedEffect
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

    val accent = when (event.state) {
        CursorState.COMPLETED -> Color(0xFF10B981) // Emerald
        CursorState.FAILED -> Color(0xFFEF4444)    // Coral Red
        CursorState.WAITING -> Color(0xFFF59E0B)   // Amber
        CursorState.CANCELLED -> Color(0xFF94A3B8)
        else -> Color(0xFF06B6D4)                  // Neon Cyan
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
                // Faint pointer travel trail
                if (sx != cx || sy != cy) {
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

                // Real click / completion ripple
                val rp = ripple.value
                if (rp in 0.01f..0.99f) {
                    drawCircle(
                        color = accent.copy(alpha = (1f - rp) * 0.72f),
                        radius = (8f + rp * 28f).dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                }

                // Computer-style pointer arrow
                val scale = 1.05.dp.toPx()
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
                        colors = listOf(Color(0xFF2563EB), accent),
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

            // Compact unobtrusive status pill beside pointer tip
            val badgeText = when (event.state) {
                CursorState.PREPARING -> event.targetDescription.ifBlank { "Preparing…" }
                CursorState.MOVING, CursorState.HOVERING -> event.targetDescription.ifBlank { event.actionType }
                CursorState.CLICKING -> event.targetDescription.ifBlank { "Click" }
                CursorState.EXECUTING -> event.targetDescription.ifBlank { "Running…" }
                CursorState.WAITING -> "Confirm required"
                CursorState.COMPLETED -> event.targetDescription.ifBlank { "Completed" }
                CursorState.FAILED -> "Failed"
                CursorState.CANCELLED -> "Cancelled"
                CursorState.IDLE -> ""
            }
            if (badgeText.isNotBlank()) {
                val pillX = (cx + with(density) { 18.dp.toPx() })
                    .coerceAtMost((widthPx - with(density) { 164.dp.toPx() }).coerceAtLeast(12f))
                val pillY = (cy + with(density) { 22.dp.toPx() })
                    .coerceAtMost((heightPx - with(density) { 42.dp.toPx() }).coerceAtLeast(12f))
                val labelTextColor = when (event.state) {
                    CursorState.FAILED -> Color(0xFFDC2626)
                    CursorState.COMPLETED -> Color(0xFF047857)
                    CursorState.WAITING -> Color(0xFFB45309)
                    else -> Color(0xFF0F172A)
                }
                Row(
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(Color(0xD4FFFFFF))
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
        }
    }
}
