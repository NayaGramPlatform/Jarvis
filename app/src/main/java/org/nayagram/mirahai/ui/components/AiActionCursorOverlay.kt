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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.cursor.CursorControlEngine
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.ui.theme.JarvisRadii
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Non-blocking, lifecycle-aware in-app Mirah AirMouse & AI Action Cursor (Phase 22 refined).
 *
 * Key UX guarantees:
 * - Never covers Settings headers, labels, or switches: suppresses the stationary manual
 *   arrow when [suppressManualPointer] is true (e.g., Settings & AirMouse studio).
 * - Replaces the old bulky top-center "You control / Resume AI / Stop" banner with a
 *   compact, collapsible, draggable bottom-end floating control chip respecting system insets.
 * - Preserves full Resume AI, Stop, and user-takeover control functionality.
 */
@Composable
fun AiActionCursorOverlay(
    event: ActionCursorEvent,
    enabled: Boolean,
    reducedMotion: Boolean,
    onAutoDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    controlState: CursorControlEngine.CursorControlState = CursorControlEngine.CursorControlState(),
    sparkleTheme: AirMousePolicy.SparkleTheme = AirMousePolicy.SparkleTheme.STARLIGHT_CYAN,
    cursorSize: AirMousePolicy.CursorSize = AirMousePolicy.CursorSize.STANDARD,
    sparkleEffectsEnabled: Boolean = true,
    suppressManualPointer: Boolean = false,
    avoidBottomControls: Boolean = false,
    routeKey: String = "",
    onUserTakeover: (Float, Float) -> Unit = { _, _ -> },
    onResumeAi: () -> Unit = {},
    onStopAutomation: () -> Unit = {}
) {
    val manualControlActive = controlState.manualModeEnabled && enabled
    val manualArrowVisible = manualControlActive && !suppressManualPointer
    val aiVisible = enabled && !reducedMotion && event.state != CursorState.IDLE
    val pointerVisible = manualArrowVisible || aiVisible

    var controlExpanded by remember(suppressManualPointer, avoidBottomControls, routeKey) { mutableStateOf(false) }
    var chipDragOffsetX by remember(avoidBottomControls) { mutableStateOf(0f) }
    var chipDragOffsetY by remember(avoidBottomControls) { mutableStateOf(0f) }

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
        pointerVisible
    ) {
        if (!pointerVisible) return@LaunchedEffect
        if (manualArrowVisible) {
            xAnim.snapTo(controlState.pointerNormX.coerceIn(0.05f, 0.95f))
            yAnim.snapTo(controlState.pointerNormY.coerceIn(0.08f, 0.90f))
            return@LaunchedEffect
        }
        val targetX = event.normalizedX.coerceIn(0.08f, 0.90f)
        val targetY = event.normalizedY.coerceIn(0.10f, 0.88f)
        trailFromX.snapTo(xAnim.value)
        trailFromY.snapTo(yAnim.value)
        launch { xAnim.animateTo(targetX, tween(260, easing = FastOutSlowInEasing)) }
        launch { yAnim.animateTo(targetY, tween(260, easing = FastOutSlowInEasing)) }
        if (event.state == CursorState.CLICKING || event.state == CursorState.COMPLETED) {
            ripple.snapTo(0.04f)
            ripple.animateTo(1f, tween(if (sparkleEffectsEnabled) 520 else 360, easing = FastOutSlowInEasing))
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
    val themePrimary = Color(sparkleTheme.primaryRgb)
    val themeSecondary = Color(sparkleTheme.secondaryRgb)
    val themeSparkle = Color(sparkleTheme.sparkleRgb)

    val accent = when {
        isUserOwner -> Color(0xFF10B981)
        event.state == CursorState.COMPLETED -> Color(0xFF10B981)
        event.state == CursorState.FAILED -> Color(0xFFEF4444)
        event.state == CursorState.WAITING -> Color(0xFFF59E0B)
        event.state == CursorState.CANCELLED -> Color(0xFF94A3B8)
        else -> themePrimary
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Pointer & click sparkle layer (suppressed over Settings forms so labels stay clear)
        AnimatedVisibility(
            visible = pointerVisible,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.fillMaxSize()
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
                                colors = listOf(Color.Transparent, accent.copy(alpha = 0.52f)),
                                start = Offset(sx, sy),
                                end = Offset(cx, cy)
                            ),
                            start = Offset(sx, sy),
                            end = Offset(cx, cy),
                            strokeWidth = 3.0.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    val rp = ripple.value
                    if (rp in 0.01f..0.99f) {
                        drawAirMouseSparkleBurst(
                            center = Offset(cx, cy),
                            progress = rp,
                            accent = accent,
                            sparkleColor = themeSparkle,
                            sparkleEnabled = sparkleEffectsEnabled
                        )
                    }

                    val scale = cursorSize.scaleFactor.dp.toPx()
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
                            else listOf(themeSecondary, accent),
                            start = Offset(cx, cy),
                            end = Offset(cx + 18f * scale, cy + 25f * scale)
                        )
                    )
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
                    )
                    if (sparkleEffectsEnabled) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.92f),
                            radius = 2.6.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }

                if (manualArrowVisible) {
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
            }
        }

        // 2. Compact, collapsible, draggable control chip (moves to TopEnd on screens with bottom composers/Ask bars)
        if (manualControlActive) {
            Box(
                modifier = (if (avoidBottomControls) {
                    val topOffsetDp = if (routeKey == "CAMERA_VISION") 104.dp else 56.dp
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = topOffsetDp, end = 12.dp)
                } else {
                    Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(end = 14.dp, bottom = 14.dp)
                })
                    .offset { IntOffset(chipDragOffsetX.roundToInt(), chipDragOffsetY.roundToInt()) }
                    .pointerInput(avoidBottomControls) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            chipDragOffsetX = (chipDragOffsetX + drag.x).coerceIn(-360f, 16f)
                            chipDragOffsetY = if (avoidBottomControls) {
                                (chipDragOffsetY + drag.y).coerceIn(-16f, 520f)
                            } else {
                                (chipDragOffsetY + drag.y).coerceIn(-680f, 16f)
                            }
                        }
                    }
            ) {
                if (!controlExpanded) {
                    Row(
                        modifier = Modifier
                            .shadow(6.dp, RoundedCornerShape(JarvisRadii.pill))
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0xECFFFFFF))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(JarvisRadii.pill))
                            .clickable(role = Role.Button) { controlExpanded = true }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Text(
                            text = "Control",
                            color = Color(0xFF0E203C),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(JarvisRadii.pill))
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0xF5FFFFFF))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.6f), RoundedCornerShape(JarvisRadii.pill))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Text(
                            text = "You control",
                            color = Color(0xFF0E203C),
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
                                .clickable(role = Role.Button) {
                                    controlExpanded = false
                                    onResumeAi()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "Stop",
                            color = Color(0xFFDC2626),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(Color(0x1ADC2626))
                                .clickable(role = Role.Button) {
                                    controlExpanded = false
                                    onStopAutomation()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "–",
                            color = Color(0xFF435B7D),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { controlExpanded = false }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Shared luminous starburst click renderer reused across AirMouse playground, Camera & Cursor overlay. */
fun DrawScope.drawAirMouseSparkleBurst(
    center: Offset,
    progress: Float,
    accent: Color,
    sparkleColor: Color,
    sparkleEnabled: Boolean
) {
    val p = progress.coerceIn(0f, 1f)
    val fade = (1f - p).coerceIn(0f, 1f)
    drawCircle(
        color = accent.copy(alpha = fade * 0.88f),
        radius = (9f + p * 42f).dp.toPx(),
        center = center,
        style = Stroke(width = (3.2f * fade + 1.0f).dp.toPx())
    )
    if (!sparkleEnabled) return
    drawCircle(
        color = sparkleColor.copy(alpha = fade * 0.92f),
        radius = (5f + p * 25f).dp.toPx(),
        center = center,
        style = Stroke(width = (2.2f * fade + 0.8f).dp.toPx())
    )
    if (p < 0.45f) {
        val coreFade = 1f - (p / 0.45f)
        drawCircle(
            color = Color.White.copy(alpha = coreFade * 0.90f),
            radius = (8f + p * 12f).dp.toPx(),
            center = center
        )
    }
    val rayCount = 8
    val rayDist = (13f + p * 44f).dp.toPx()
    val path = Path()
    for (i in 0 until rayCount) {
        val angle = (i * (2.0 * PI / rayCount)) + (p * 0.45)
        val distMult = if (i % 2 == 0) 1.0 else 0.72
        val sx = center.x + (cos(angle) * rayDist * distMult).toFloat()
        val sy = center.y + (sin(angle) * rayDist * distMult).toFloat()
        val sr = (if (i % 2 == 0) 7.5f else 5.0f).dp.toPx() * (0.4f + fade * 0.8f)
        val inner = sr * 0.34f
        path.reset()
        path.moveTo(sx, sy - sr)
        path.lineTo(sx + inner, sy - inner)
        path.lineTo(sx + sr, sy)
        path.lineTo(sx + inner, sy + inner)
        path.lineTo(sx, sy + sr)
        path.lineTo(sx - inner, sy + inner)
        path.lineTo(sx - sr, sy)
        path.lineTo(sx - inner, sy - inner)
        path.close()
        drawPath(
            path = path,
            color = if (i % 2 == 0) sparkleColor.copy(alpha = fade) else accent.copy(alpha = fade * 0.94f)
        )
    }
}
