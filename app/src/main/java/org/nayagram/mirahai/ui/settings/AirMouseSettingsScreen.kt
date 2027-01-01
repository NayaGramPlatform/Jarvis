package org.nayagram.mirahai.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.cursor.FloatingAirMouseOverlay
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.MirahSwitch
import org.nayagram.mirahai.ui.components.drawAirMouseSparkleBurst
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Dedicated Mirah AirMouse Control Studio (Phases 21 & 22).
 *
 * Truthful system-wide control:
 * - Shows real 7-state Accessibility lifecycle (DISCONNECTED / CONNECTING / READY /
 *   POINTER ACTIVE / GESTURE RUNNING / PAUSED / ACTION FAILED).
 * - Launches the real persistent floating AirMouse handle + trackpad + pointer overlay.
 * - Live sparkle playground with 4 themes, size, sensitivity, smoothing, and click sound.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AirMouseSettingsScreen(
    floatingCursorEnabled: Boolean,
    systemGesturesEnabled: Boolean,
    clickSoundEnabled: Boolean,
    sparkleEffectsEnabled: Boolean,
    sparkleTheme: AirMousePolicy.SparkleTheme,
    cursorSize: AirMousePolicy.CursorSize,
    smoothingPreset: HandTrackingPolicy.PointerSmoothingPreset,
    sensitivity: AirMousePolicy.Sensitivity = AirMousePolicy.Sensitivity.BALANCED,
    onToggleFloatingCursor: (Boolean) -> Unit,
    onToggleSystemGestures: (Boolean) -> Unit,
    onToggleClickSound: (Boolean) -> Unit,
    onToggleSparkleEffects: (Boolean) -> Unit,
    onSelectSparkleTheme: (AirMousePolicy.SparkleTheme) -> Unit,
    onSelectCursorSize: (AirMousePolicy.CursorSize) -> Unit,
    onSelectSmoothing: (HandTrackingPolicy.PointerSmoothingPreset) -> Unit,
    onSelectSensitivity: (AirMousePolicy.Sensitivity) -> Unit = {},
    onPreviewClickSound: (RoboticSoundCue) -> Unit,
    onOpenCameraHandMouse: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var settingsEnabled by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabledInSettings(context))
    }
    val serviceConnected by JarvisAccessibilityService.serviceConnectedFlow.collectAsState()
    val serviceInstance = if (serviceConnected) JarvisAccessibilityService.instance else null
    val overlaySnap by (serviceInstance?.currentAirMouseFlow()?.collectAsState()
        ?: remember { mutableStateOf(FloatingAirMouseOverlay.OverlaySnapshot()) })

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                settingsEnabled = JarvisAccessibilityService.isEnabledInSettings(context)
                JarvisAccessibilityService.instance?.syncAirMousePreferences()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val airMouseState = AirMousePolicy.resolveServiceState(
        settingsEnabled = settingsEnabled,
        serviceConnected = serviceConnected && serviceInstance != null,
        pointerActive = overlaySnap.active,
        gestureRunning = overlaySnap.gestureRunning,
        paused = overlaySnap.paused,
        lastActionFailed = overlaySnap.lastActionFailed
    )

    var actionFeedback by remember { mutableStateOf("") }
    var previewPoint by remember { mutableStateOf(Offset(0.5f, 0.48f)) }
    val burstProgress = remember { Animatable(0f) }

    val primaryColor = Color(sparkleTheme.primaryRgb)
    val secondaryColor = Color(sparkleTheme.secondaryRgb)
    val sparkleColor = Color(sparkleTheme.sparkleRgb)

    fun triggerPreviewBurst(nx: Float, ny: Float) {
        previewPoint = Offset(nx.coerceIn(0.08f, 0.92f), ny.coerceIn(0.14f, 0.86f))
        if (clickSoundEnabled) {
            onPreviewClickSound(RoboticSoundCue.AIR_MOUSE_CLICK)
        }
        scope.launch {
            burstProgress.snapTo(0.04f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(if (sparkleEffectsEnabled) 560 else 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val statusColor = when (airMouseState) {
        AirMousePolicy.AirMouseState.POINTER_ACTIVE -> palette.emerald
        AirMousePolicy.AirMouseState.GESTURE_RUNNING -> palette.accent
        AirMousePolicy.AirMouseState.READY -> palette.cyan
        AirMousePolicy.AirMouseState.CONNECTING -> Color(0xFFD97706)
        AirMousePolicy.AirMouseState.PAUSED -> Color(0xFFD97706)
        AirMousePolicy.AirMouseState.ACTION_FAILED -> palette.error
        AirMousePolicy.AirMouseState.SERVICE_DISCONNECTED -> Color(0xFFD97706)
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MirahGlassCard(
                    shape = RoundedCornerShape(JarvisRadii.pill),
                    contentPadding = 0.dp,
                    elevation = 4.dp,
                    onClick = onBack
                ) {
                    Text(
                        text = "← Back",
                        color = palette.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                Text(
                    text = AirMousePolicy.BRAND_NAME,
                    color = palette.primary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(JarvisRadii.pill))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (airMouseState == AirMousePolicy.AirMouseState.POINTER_ACTIVE) "LIVE"
                        else if (serviceConnected) "READY" else "OFF",
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Real System-Wide Service State & Primary Launcher Card
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = airMouseState.displayLabel,
                                color = statusColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = when (airMouseState) {
                                    AirMousePolicy.AirMouseState.SERVICE_DISCONNECTED ->
                                        "Enable Mirah AI Accessibility to show the floating handle & trackpad over apps."
                                    AirMousePolicy.AirMouseState.CONNECTING ->
                                        "Enabled in Settings — waiting for Android to finish connecting the service."
                                    AirMousePolicy.AirMouseState.POINTER_ACTIVE ->
                                        "Floating handle & pointer are live over supported apps. Use the trackpad to move & click."
                                    AirMousePolicy.AirMouseState.GESTURE_RUNNING ->
                                        "Executing authorized Accessibility gesture…"
                                    AirMousePolicy.AirMouseState.PAUSED ->
                                        "Pointer is paused. Tap Resume in the floating trackpad or below."
                                    AirMousePolicy.AirMouseState.ACTION_FAILED ->
                                        overlaySnap.lastActionResult.ifBlank { "Last gesture was cancelled or rejected." }
                                    AirMousePolicy.AirMouseState.READY ->
                                        "Accessibility connected. Launch the floating AirMouse handle to control any supported app."
                                },
                                color = palette.secondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    if (!settingsEnabled && !serviceConnected) {
                        MirahPrimaryButton(
                            text = "Open Accessibility Settings",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (serviceInstance != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MirahPrimaryButton(
                                text = if (overlaySnap.active) "Stop AirMouse" else "Launch Floating AirMouse",
                                onClick = {
                                    if (overlaySnap.active) {
                                        serviceInstance.stopFloatingAirMouse()
                                        actionFeedback = "Floating AirMouse stopped."
                                    } else {
                                        onToggleFloatingCursor(true)
                                        val ok = serviceInstance.startFloatingAirMouse(expandTrackpad = true)
                                        actionFeedback = if (ok) {
                                            "Floating handle & trackpad launched! Switch to any app to steer & click."
                                        } else {
                                            "Could not attach overlay — reconnect Accessibility and retry."
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (overlaySnap.active) {
                                MirahSecondaryButton(
                                    text = if (overlaySnap.paused) "Resume" else "Pause",
                                    textColor = palette.accent,
                                    onClick = {
                                        serviceInstance.setFloatingAirMousePaused(!overlaySnap.paused)
                                    }
                                )
                            }
                        }
                        if (overlaySnap.active && !systemGesturesEnabled) {
                            MirahSecondaryButton(
                                text = "Enable Touch Control (Required to Click)",
                                textColor = Color(0xFFD97706),
                                onClick = {
                                    onToggleSystemGestures(true)
                                    serviceInstance.syncAirMousePreferences()
                                    actionFeedback = "System Touch Control enabled — now you can click outside Mirah AI!"
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (overlaySnap.active) {
                            MirahSecondaryButton(
                                text = "Test on Home Screen (Outside App)",
                                textColor = palette.accent,
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_MAIN)
                                                .addCategory(Intent.CATEGORY_HOME)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        MirahSecondaryButton(
                            text = "Refresh Connection",
                            textColor = palette.accent,
                            onClick = {
                                settingsEnabled = JarvisAccessibilityService.isEnabledInSettings(context)
                                actionFeedback = if (JarvisAccessibilityService.isConnected()) {
                                    "Service connected and ready."
                                } else {
                                    "Still waiting for Android to bind the AccessibilityService. Try toggling it off and on once."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (actionFeedback.isNotBlank() || overlaySnap.lastActionResult.isNotBlank()) {
                        Text(
                            text = actionFeedback.ifBlank { overlaySnap.lastActionResult },
                            color = palette.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Live Interactive Sparkling Playground Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0A1930), Color(0xFF132D58), Color(0xFF0E2344))
                        )
                    )
                    .border(1.5.dp, primaryColor.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                    .pointerInput(sparkleTheme, cursorSize, sparkleEffectsEnabled, clickSoundEnabled) {
                        detectTapGestures { offset ->
                            triggerPreviewBurst(
                                nx = offset.x / size.width.coerceAtLeast(1),
                                ny = offset.y / size.height.coerceAtLeast(1)
                            )
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = previewPoint.x * size.width
                    val cy = previewPoint.y * size.height
                    if (burstProgress.value in 0.01f..0.99f) {
                        drawAirMouseSparkleBurst(
                            center = Offset(cx, cy),
                            progress = burstProgress.value,
                            accent = primaryColor,
                            sparkleColor = sparkleColor,
                            sparkleEnabled = sparkleEffectsEnabled
                        )
                    }
                    val scale = cursorSize.scaleFactor.dp.toPx()
                    val arrow = Path().apply {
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
                        path = arrow,
                        brush = Brush.linearGradient(
                            colors = listOf(secondaryColor, primaryColor),
                            start = Offset(cx, cy),
                            end = Offset(cx + 18f * scale, cy + 26f * scale)
                        )
                    )
                    drawPath(
                        path = arrow,
                        color = Color.White,
                        style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
                    )
                    if (sparkleEffectsEnabled) {
                        drawCircle(Color.White, radius = 2.8.dp.toPx(), center = Offset(cx, cy))
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Tap here to preview click-in-place sparkle & sound",
                        color = Color(0xF0FFFFFF),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${sparkleTheme.displayName} · ${sparkleTheme.banglaLabel}",
                        color = sparkleColor.copy(alpha = 0.9f),
                        fontSize = 10.5.sp
                    )
                }
            }

            // Core Controls
            MirahSectionHeader(title = "AirMouse Control")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AirMouseToggleRow(
                        title = "Floating Visual Cursor",
                        subtitle = "Show the glowing pointer over supported apps while active",
                        checked = floatingCursorEnabled,
                        onCheckedChange = {
                            onToggleFloatingCursor(it)
                            if (it) {
                                val svc = JarvisAccessibilityService.instance
                                if (svc != null) {
                                    val ok = svc.startFloatingAirMouse(expandTrackpad = true)
                                    actionFeedback = if (ok) {
                                        "Floating AirMouse launched! Switch to any app to steer & click."
                                    } else {
                                        "Overlay failed to attach — reconnect Accessibility and retry."
                                    }
                                }
                            } else {
                                JarvisAccessibilityService.instance?.stopFloatingAirMouse()
                            }
                        }
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        title = "System Touch & Click Control",
                        subtitle = "Allow real click, long-press, drag & scroll via AccessibilityService",
                        checked = systemGesturesEnabled,
                        onCheckedChange = {
                            onToggleSystemGestures(it)
                            JarvisAccessibilityService.instance?.syncAirMousePreferences()
                        }
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        title = "Sparkling Click Sound",
                        subtitle = "Play soft chime when AirMouse clicks in place",
                        checked = clickSoundEnabled,
                        onCheckedChange = {
                            onToggleClickSound(it)
                            JarvisAccessibilityService.instance?.syncAirMousePreferences()
                        }
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        title = "Bright Sparkle Effects",
                        subtitle = "Double luminous shockwave + 8-ray diamond starburst",
                        checked = sparkleEffectsEnabled,
                        onCheckedChange = {
                            onToggleSparkleEffects(it)
                            JarvisAccessibilityService.instance?.syncAirMousePreferences()
                        }
                    )
                }
            }

            // Sparkle FX Theme Picker
            MirahSectionHeader(title = "Sparkle FX Theme")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AirMousePolicy.SparkleTheme.entries.forEach { option ->
                    val selected = option == sparkleTheme
                    val swatchColor = Color(option.primaryRgb)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(if (selected) swatchColor.copy(alpha = 0.20f) else palette.surfaceElevated)
                            .border(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) swatchColor else palette.divider,
                                shape = RoundedCornerShape(JarvisRadii.pill)
                            )
                            .clickable(role = Role.Button) {
                                onSelectSparkleTheme(option)
                                JarvisAccessibilityService.instance?.syncAirMousePreferences()
                                triggerPreviewBurst(0.5f, 0.48f)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(1.dp, Color.White, CircleShape)
                        )
                        Text(
                            text = option.displayName,
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Size, Sensitivity & Hand Smoothing
            MirahSectionHeader(title = "Size, Sensitivity & Smoothing")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cursor Size", color = palette.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AirMousePolicy.CursorSize.entries.forEach { sizeOption ->
                            val selected = sizeOption == cursorSize
                            ChoicePill(
                                label = sizeOption.displayName,
                                selected = selected,
                                activeColor = primaryColor,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onSelectCursorSize(sizeOption)
                                    JarvisAccessibilityService.instance?.syncAirMousePreferences()
                                }
                            )
                        }
                    }

                    Text("Trackpad Sensitivity", color = palette.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AirMousePolicy.Sensitivity.entries.forEach { option ->
                            val selected = option == sensitivity
                            ChoicePill(
                                label = option.displayName,
                                selected = selected,
                                activeColor = palette.accent,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onSelectSensitivity(option)
                                    JarvisAccessibilityService.instance?.syncAirMousePreferences()
                                }
                            )
                        }
                    }

                    Text("Camera Hand Smoothing", color = palette.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HandTrackingPolicy.PointerSmoothingPreset.entries.forEach { preset ->
                            val selected = preset == smoothingPreset
                            ChoicePill(
                                label = preset.label,
                                selected = selected,
                                activeColor = palette.emerald,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectSmoothing(preset) }
                            )
                        }
                    }
                }
            }

            // Secondary actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MirahSecondaryButton(
                    text = "Camera Hand Mouse",
                    textColor = palette.primary,
                    onClick = onOpenCameraHandMouse,
                    modifier = Modifier.weight(1f)
                )
                MirahSecondaryButton(
                    text = "Test Sparkle",
                    textColor = palette.accent,
                    onClick = { triggerPreviewBurst(0.5f, 0.45f) }
                )
            }

            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.md),
                contentPadding = 12.dp
            ) {
                Text(
                    text = "Android Platform Note: Ordinary screen touches remain completely usable. " +
                        "Android does not allow apps to hijack global touches everywhere, so Mirah AirMouse uses a " +
                        "compact floating handle and trackpad over supported apps to steer the pointer and execute real " +
                        "clicks, long-presses, drags, and scrolls via your authorized AccessibilityService.",
                    color = palette.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) activeColor.copy(alpha = 0.16f) else palette.surfaceElevated)
            .border(1.dp, if (selected) activeColor else palette.divider, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) activeColor else palette.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AirMouseToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = palette.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = palette.secondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )
        }
        MirahSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
