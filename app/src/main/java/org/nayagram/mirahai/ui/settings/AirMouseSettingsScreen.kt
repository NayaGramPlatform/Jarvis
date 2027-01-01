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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.drawAirMouseSparkleBurst
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Dedicated Settings screen for Mirah AirMouse (Phase 21).
 *
 * Includes:
 * - Interactive live sparkling playground (tap anywhere to preview click FX + sound).
 * - Honest Accessibility Service authorization status & one-tap Android Settings link.
 * - Explicit opt-in toggle for real system touch/click dispatch via AccessibilityService.
 * - Sparkle FX theme, cursor size, smoothing speed, and sound controls.
 */
@Composable
fun AirMouseSettingsScreen(
    floatingCursorEnabled: Boolean,
    systemGesturesEnabled: Boolean,
    clickSoundEnabled: Boolean,
    sparkleEffectsEnabled: Boolean,
    sparkleTheme: AirMousePolicy.SparkleTheme,
    cursorSize: AirMousePolicy.CursorSize,
    smoothingPreset: HandTrackingPolicy.PointerSmoothingPreset,
    onToggleFloatingCursor: (Boolean) -> Unit,
    onToggleSystemGestures: (Boolean) -> Unit,
    onToggleClickSound: (Boolean) -> Unit,
    onToggleSparkleEffects: (Boolean) -> Unit,
    onSelectSparkleTheme: (AirMousePolicy.SparkleTheme) -> Unit,
    onSelectCursorSize: (AirMousePolicy.CursorSize) -> Unit,
    onSelectSmoothing: (HandTrackingPolicy.PointerSmoothingPreset) -> Unit,
    onPreviewClickSound: (RoboticSoundCue) -> Unit,
    onOpenCameraHandMouse: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var accessibilityOn by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabled(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var previewPoint by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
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

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top navigation bar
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
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Text(
                    text = AirMousePolicy.BRAND_NAME,
                    color = palette.primary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.width(64.dp))
            }

            // Live Interactive Sparkling Playground Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF071120), Color(0xFF0F1D36), Color(0xFF0A1424))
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
                        text = "Tap anywhere here to preview sparkle & click sound",
                        color = Color(0xE6FFFFFF),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${sparkleTheme.displayName} · ${sparkleTheme.banglaLabel}",
                        color = sparkleColor.copy(alpha = 0.85f),
                        fontSize = 10.5.sp
                    )
                }
            }

            // Accessibility Status & Authorization Card
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.lg),
                contentPadding = 14.dp,
                accentBorder = if (accessibilityOn) Color(0xFF10B981).copy(alpha = 0.55f) else Color(0xFFF59E0B).copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (accessibilityOn) Color(0xFF10B981) else Color(0xFFF59E0B))
                            )
                            Text(
                                text = if (accessibilityOn) "Phone Control Active" else "Accessibility Required",
                                color = palette.primary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (accessibilityOn) {
                                "AirMouse can show its luminous cursor and perform authorized taps across apps."
                            } else {
                                "Enable Mirah AI Accessibility in Android Settings to use AirMouse over other apps."
                            },
                            color = palette.secondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                    if (!accessibilityOn) {
                        Spacer(Modifier.width(8.dp))
                        MirahSecondaryButton(
                            text = "Enable",
                            textColor = palette.accent,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // Core Control Toggles
            MirahSectionHeader(title = "AirMouse Control")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    AirMouseToggleRow(
                        label = "Floating Visual Cursor",
                        subtitle = "Display the glowing Mirah AirMouse pointer over supported apps",
                        checked = floatingCursorEnabled,
                        onCheckedChange = onToggleFloatingCursor
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        label = "System Touch & Click Control",
                        subtitle = "Allow pinch-click to perform real taps across apps via your authorized Accessibility Service",
                        checked = systemGesturesEnabled,
                        onCheckedChange = onToggleSystemGestures
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        label = "Sparkling Click Sound",
                        subtitle = "Bright chime click played when AirMouse clicks a target",
                        checked = clickSoundEnabled,
                        onCheckedChange = onToggleClickSound
                    )
                    HairlineDivider()
                    AirMouseToggleRow(
                        label = "Bright Sparkle Effects",
                        subtitle = "Double luminous shockwave ring + 8-ray diamond starburst on click",
                        checked = sparkleEffectsEnabled,
                        onCheckedChange = onToggleSparkleEffects
                    )
                }
            }

            // Click FX Theme Picker
            MirahSectionHeader(title = "Sparkle FX Theme")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                triggerPreviewBurst(0.5f, 0.5f)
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

            // Cursor Size & Smoothing
            MirahSectionHeader(title = "Pointer Size & Smoothing")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AirMousePolicy.CursorSize.entries.forEach { sizeOption ->
                            val selected = sizeOption == cursorSize
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) primaryColor.copy(alpha = 0.18f) else palette.surfaceElevated)
                                    .border(1.dp, if (selected) primaryColor else palette.divider, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { onSelectCursorSize(sizeOption) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sizeOption.displayName,
                                    color = if (selected) primaryColor else palette.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HandTrackingPolicy.PointerSmoothingPreset.entries.forEach { preset ->
                            val selected = preset == smoothingPreset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.emerald.copy(alpha = 0.18f) else palette.surfaceElevated)
                                    .border(1.dp, if (selected) palette.emerald else palette.divider, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { onSelectSmoothing(preset) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    color = if (selected) palette.emerald else palette.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MirahPrimaryButton(
                    text = "Launch Hand Mouse",
                    onClick = onOpenCameraHandMouse,
                    modifier = Modifier.weight(1f)
                )
                MirahSecondaryButton(
                    text = "Test Sparkle",
                    textColor = palette.accent,
                    onClick = { triggerPreviewBurst(0.5f, 0.45f) }
                )
            }

            Text(
                text = "Mirah AirMouse works only with your explicit authorization. You can pause or stop pointer control at any time.",
                color = palette.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun AirMouseToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, color = palette.primary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = palette.muted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.cyan
            )
        )
    }
}
