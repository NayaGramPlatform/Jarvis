package org.nayagram.mirahai.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.BuildConfig
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.audio.SoundCategory
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.ThemeMode
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahThemeModeSelector
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import org.nayagram.mirahai.vision.CameraVisionPolicy
import org.nayagram.mirahai.voice.VoiceSessionManager

/**
 * Phase 22 Luxury 11-Section Control Center (Light Glass First, Dark-Ready, Zero Dead Toggles).
 *
 * Organized into 11 clear collapsible groups with calm spacing, crisp vector icon badges,
 * live status pills, and comfortable touch targets:
 * 1. Profile & AI Identity
 * 2. AI Character — Mirah, Maya & Azir
 * 3. Voice & Speech
 * 4. Language & Wake Word
 * 5. AirMouse & Cursor Control
 * 6. Camera Vision
 * 7. Permissions & Privacy
 * 8. Memory & Personalization
 * 9. Integrations
 * 10. Appearance & Accessibility
 * 11. About & Diagnostics
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    maskedApiKey: String,
    selectedVoice: String,
    selectedPersona: AssistantPersona,
    selectedLanguage: String,
    memoryEnabled: Boolean,
    useFirebaseLiveVoice: Boolean,
    confirmRoutineActions: Boolean,
    wakeWordEnabled: Boolean,
    isDarkTheme: Boolean,
    sceneThemeTitle: String = "Neon Ring",
    onBack: () -> Unit,
    onOpenApiKey: () -> Unit,
    onToggleFirebaseLiveVoice: (Boolean) -> Unit,
    onOpenVoicePicker: () -> Unit,
    onOpenPersonaPicker: () -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenMemoryPrivacy: () -> Unit,
    onToggleConfirmRoutineActions: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit = {},
    onOpenPhoneControlExplainer: () -> Unit,
    onOpenCapabilityDashboard: () -> Unit,
    onOpenIntegrationManager: () -> Unit,
    onOpenRecentActivity: () -> Unit,
    sfxEnabled: Boolean = true,
    sfxVolume: Float = 0.45f,
    bootSequenceEnabled: Boolean = true,
    bootSoundEnabled: Boolean = true,
    reducedMotion: Boolean = false,
    onToggleSfx: (Boolean) -> Unit = {},
    onChangeSfxVolume: (Float) -> Unit = {},
    onToggleBootSequence: (Boolean) -> Unit = {},
    onToggleBootSound: (Boolean) -> Unit = {},
    onToggleReducedMotion: (Boolean) -> Unit = {},
    cursorAnimationsEnabled: Boolean = true,
    cursorSoundEnabled: Boolean = true,
    floatingCursorEnabled: Boolean = true,
    onToggleCursorAnimations: (Boolean) -> Unit = {},
    onToggleCursorSound: (Boolean) -> Unit = {},
    onToggleFloatingCursor: (Boolean) -> Unit = {},
    sfxMuted: Boolean = false,
    buttonSoundsEnabled: Boolean = true,
    notificationSoundsEnabled: Boolean = true,
    voiceSoundsEnabled: Boolean = true,
    onToggleSfxMuted: (Boolean) -> Unit = {},
    onToggleButtonSounds: (Boolean) -> Unit = {},
    onToggleNotificationSounds: (Boolean) -> Unit = {},
    onToggleVoiceSounds: (Boolean) -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenSecurityCenter: () -> Unit = {},
    onOpenDashboardCustomize: () -> Unit = {},
    startupVolume: Float = sfxVolume,
    buttonVolume: Float = sfxVolume,
    notificationVolume: Float = sfxVolume,
    voiceVolume: Float = sfxVolume,
    onChangeCategoryVolume: (SoundCategory, Float) -> Unit = { _, _ -> },
    onPreviewSound: (RoboticSoundCue) -> Unit = {},
    themeMode: ThemeMode = if (isDarkTheme) ThemeMode.DARK else ThemeMode.LIGHT,
    onSelectThemeMode: (ThemeMode) -> Unit = { mode -> onToggleTheme(mode == ThemeMode.DARK) },
    voiceDeliveryMode: VoiceSessionManager.DeliveryMode = VoiceSessionManager.DeliveryMode.CONVERSATION,
    onSelectVoiceDeliveryMode: (VoiceSessionManager.DeliveryMode) -> Unit = {},
    manualCursorMode: Boolean = false,
    onToggleManualCursorMode: (Boolean) -> Unit = {},
    cameraUseFrontDefault: Boolean = false,
    onToggleCameraUseFrontDefault: (Boolean) -> Unit = {},
    onOpenCameraVision: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenAirMouse: () -> Unit = {},
    airMouseThemeLabel: String = "Starlight Cyan",
    voiceSubtitleState: VoiceSessionManager.VoiceSubtitleState = VoiceSessionManager.VoiceSubtitleState()
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessibilitySettingsOn by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabledInSettings(context))
    }
    val accessibilityConnected by JarvisAccessibilityService.serviceConnectedFlow.collectAsState()
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilitySettingsOn = JarvisAccessibilityService.isEnabledInSettings(context)
                cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val airMouseLiveState = AirMousePolicy.resolveServiceState(
        settingsEnabled = accessibilitySettingsOn,
        serviceConnected = accessibilityConnected && JarvisAccessibilityService.isConnected(),
        pointerActive = JarvisAccessibilityService.instance?.isFloatingAirMouseActive() == true
    )
    val integrationSummary = remember {
        ExternalIntegrationManager.statusSummary(ExternalIntegrationCatalog.all())
    }

    // Keep the top-priority groups open by default; heavy sub-lists collapse neatly.
    var openSoundSliders by remember { mutableStateOf(false) }
    var openDiagnostics by remember { mutableStateOf(false) }
    var openAppearance by remember { mutableStateOf(true) }
    var openCursor by remember { mutableStateOf(true) }
    var openPermissions by remember { mutableStateOf(false) }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsTopBar(title = "Settings", backLabel = "Done", onBack = onBack)

            // Luxury Persona Hero Identity Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (palette.isDark) {
                                listOf(Color(0xFF17366B), Color(0xFF112954), Color(0xFF1E2D5F))
                            } else {
                                listOf(Color(0xFFFFFFFF), Color(0xFFEAF3FF), Color(0xFFF3EEFF))
                            }
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (palette.isDark) Color(0x5522D3EE) else Color(0x992563EB).copy(alpha = 0.25f),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.accent, palette.cyan)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedPersona.displayName.take(1).uppercase(),
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Control Center",
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = selectedPersona.displayName,
                                color = palette.primary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                                color = palette.secondary,
                                fontSize = 11.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(palette.accent.copy(alpha = 0.12f))
                                .clickable(role = Role.Button, onClick = onOpenProfile)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Profile",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Crisp live status chips row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LuxuryStatusChip(
                            label = if (maskedApiKey == "not set") "API Key Missing" else "Gemini Connected",
                            tint = if (maskedApiKey == "not set") Color(0xFFD97706) else palette.emerald
                        )
                        LuxuryStatusChip(
                            label = airMouseLiveState.displayLabel.lowercase().replaceFirstChar { it.uppercase() },
                            tint = when (airMouseLiveState) {
                                AirMousePolicy.AirMouseState.POINTER_ACTIVE -> palette.emerald
                                AirMousePolicy.AirMouseState.READY -> palette.cyan
                                else -> Color(0xFFD97706)
                            }
                        )
                        LuxuryStatusChip(
                            label = MemoryPolicy.languageDisplayLabel(selectedLanguage),
                            tint = palette.lavender
                        )
                    }
                }
            }

            // 1. Profile & AI Identity
            LuxurySectionCard(
                index = "1",
                title = "Profile & AI Identity",
                subtitle = "নাম, দক্ষতা এবং ড্যাশবোর্ড লেআউট",
                accent = palette.accent,
                iconKind = SettingsIconKind.PROFILE
            ) {
                SettingsActionRow(label = "Profile & AI Skills", value = "Manage", onClick = onOpenProfile)
                HairlineDivider()
                SettingsActionRow(label = "Home Dashboard Layout", value = "Customize", onClick = onOpenDashboardCustomize)
                HairlineDivider()
                SettingsActionRow(
                    label = "API Key (Voice & Vision)",
                    value = if (maskedApiKey == "not set") "Set key" else maskedApiKey,
                    onClick = onOpenApiKey
                )
            }

            // 2. AI Character — Mirah, Maya & Azir
            LuxurySectionCard(
                index = "2",
                title = "AI Character",
                subtitle = "Mirah, Maya ও Azir — সবার ক্ষমতা সমান",
                accent = palette.lavender,
                iconKind = SettingsIconKind.PERSONA
            ) {
                SettingsActionRow(label = "Active Character", value = selectedPersona.displayName, onClick = onOpenPersonaPicker)
                HairlineDivider()
                SettingsActionRow(label = "Capability Dashboard", value = "Equal Tools", onClick = onOpenCapabilityDashboard)
            }

            // 3. Voice & Speech
            LuxurySectionCard(
                index = "3",
                title = "Voice & Speech",
                subtitle = "ভয়েস স্টাইল, গল্প বলা এবং সাউন্ড এফেক্ট",
                accent = palette.cyan,
                iconKind = SettingsIconKind.VOICE
            ) {
                SettingsActionRow(label = "Voice", value = selectedVoice, onClick = onOpenVoicePicker)
                HairlineDivider()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Voice Delivery Mode",
                        style = JarvisTypography.bodyLight.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = palette.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceSessionManager.DeliveryMode.entries.forEach { mode ->
                            val selected = mode == voiceDeliveryMode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(JarvisRadii.pill))
                                    .background(if (selected) palette.accent else palette.surfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) palette.accent else palette.divider,
                                        RoundedCornerShape(JarvisRadii.pill)
                                    )
                                    .clickable(role = Role.RadioButton) { onSelectVoiceDeliveryMode(mode) }
                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = mode.displayLabel,
                                    color = if (selected) Color.White else palette.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                HairlineDivider()
                SettingsToggleRow(
                    label = "Firebase Live (Beta)",
                    subtitle = if (useFirebaseLiveVoice) "Auto-falls back to saved API key if unavailable" else "Off (recommended) · uses your saved API key",
                    checked = useFirebaseLiveVoice,
                    onCheckedChange = onToggleFirebaseLiveVoice
                )
                HairlineDivider()
                SettingsExpandHeader(
                    label = "Sound Effects & Volume Controls",
                    summary = if (sfxMuted) "Muted" else "${(sfxVolume * 100).toInt()}%",
                    expanded = openSoundSliders,
                    onToggle = { openSoundSliders = !openSoundSliders }
                )
                AnimatedVisibility(
                    visible = openSoundSliders,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        HairlineDivider()
                        SettingsToggleRow(label = "Startup Boot Sequence", checked = bootSequenceEnabled, onCheckedChange = onToggleBootSequence)
                        HairlineDivider()
                        SettingsToggleRow(label = "Sound Effects", checked = sfxEnabled, onCheckedChange = onToggleSfx)
                        HairlineDivider()
                        SettingsToggleRow(label = "Mute All Robotic Audio", checked = sfxMuted, onCheckedChange = onToggleSfxMuted)
                        HairlineDivider()
                        SettingsToggleRow(label = "Startup Boot Audio", checked = bootSoundEnabled, onCheckedChange = onToggleBootSound)
                        HairlineDivider()
                        SettingsToggleRow(label = "Button & Navigation Sounds", checked = buttonSoundsEnabled, onCheckedChange = onToggleButtonSounds)
                        HairlineDivider()
                        SettingsToggleRow(label = "Notification & Status Sounds", checked = notificationSoundsEnabled, onCheckedChange = onToggleNotificationSounds)
                        HairlineDivider()
                        SettingsToggleRow(label = "Voice Cue Sounds", checked = voiceSoundsEnabled, onCheckedChange = onToggleVoiceSounds)
                        HairlineDivider()
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Master Volume", style = JarvisTypography.label, color = palette.primary)
                                Text("${(sfxVolume * 100).toInt()}%", style = JarvisTypography.label, color = palette.accent)
                            }
                            Slider(
                                value = sfxVolume,
                                onValueChange = onChangeSfxVolume,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.divider
                                )
                            )
                            listOf(
                                Triple(SoundCategory.STARTUP, "Startup", startupVolume),
                                Triple(SoundCategory.BUTTON, "Buttons", buttonVolume),
                                Triple(SoundCategory.NOTIFICATION, "Notifications", notificationVolume),
                                Triple(SoundCategory.VOICE, "Voice Cues", voiceVolume)
                            ).forEach { (cat, label, vol) ->
                                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, style = JarvisTypography.caption, color = palette.secondary)
                                    Text("${(vol * 100).toInt()}%", style = JarvisTypography.caption, color = palette.accent)
                                }
                                Slider(
                                    value = vol,
                                    onValueChange = { onChangeCategoryVolume(cat, it) },
                                    colors = SliderDefaults.colors(
                                        thumbColor = palette.cyan,
                                        activeTrackColor = palette.cyan,
                                        inactiveTrackColor = palette.divider
                                    )
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Preview Sounds", style = JarvisTypography.caption, color = palette.secondary)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    RoboticSoundCue.POWER_ON to "Power",
                                    RoboticSoundCue.AI_CORE_ACTIVATION to "Core",
                                    RoboticSoundCue.LISTENING to "Listen",
                                    RoboticSoundCue.PROCESSING to "Think",
                                    RoboticSoundCue.ACTION_EXECUTE to "Action",
                                    RoboticSoundCue.AIR_MOUSE_CLICK to "Click",
                                    RoboticSoundCue.SUCCESS to "Ready",
                                    RoboticSoundCue.ERROR_ALERT to "Error",
                                    RoboticSoundCue.RECOVERY_DONE to "Recover",
                                    RoboticSoundCue.SHUTDOWN to "Off"
                                ).forEach { (cue, label) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(JarvisRadii.pill))
                                            .background(palette.surfaceElevated)
                                            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(JarvisRadii.pill))
                                            .clickable(role = Role.Button) { onPreviewSound(cue) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Language & Wake Word
            LuxurySectionCard(
                index = "4",
                title = "Language & Wake Word",
                subtitle = "বাংলা, English ও ওয়েক ওয়ার্ড",
                accent = palette.emerald,
                iconKind = SettingsIconKind.LANGUAGE
            ) {
                SettingsActionRow(
                    label = "Language",
                    value = MemoryPolicy.languageDisplayLabel(selectedLanguage),
                    onClick = onCycleLanguage
                )
                HairlineDivider()
                SettingsToggleRow(
                    label = "Wake Word",
                    subtitle = "Hands-free activation when Mirah AI listens",
                    checked = wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord
                )
            }

            // 5. AirMouse & Cursor Control
            LuxurySectionCard(
                index = "5",
                title = "AirMouse & Cursor Control",
                subtitle = "ফ্লোটিং হ্যান্ডেল, ট্র্যাকপ্যাড ও ক্লিক সাউন্ড",
                accent = palette.cyan,
                iconKind = SettingsIconKind.CURSOR,
                trailingStatus = airMouseLiveState.displayLabel.lowercase().replaceFirstChar { it.uppercase() },
                expanded = openCursor,
                onToggleExpanded = { openCursor = !openCursor }
            ) {
                SettingsActionRow(
                    label = "Open Mirah AirMouse Studio",
                    value = airMouseThemeLabel,
                    onClick = onOpenAirMouse
                )
                HairlineDivider()
                SettingsToggleRow(
                    label = "Floating Cursor Over Apps",
                    subtitle = "Persistent handle & trackpad over supported apps via AccessibilityService",
                    checked = floatingCursorEnabled,
                    onCheckedChange = onToggleFloatingCursor
                )
                HairlineDivider()
                SettingsToggleRow(
                    label = "Cursor Click Sound",
                    subtitle = "Soft sparkling audio tick on every real AirMouse click",
                    checked = cursorSoundEnabled,
                    onCheckedChange = onToggleCursorSound
                )
                HairlineDivider()
                SettingsToggleRow(
                    label = "AI Action Cursor",
                    subtitle = "Shows a computer-style pointer for real AI actions inside Mirah AI",
                    checked = cursorAnimationsEnabled,
                    onCheckedChange = onToggleCursorAnimations
                )
                HairlineDivider()
                SettingsToggleRow(
                    label = "Manual Cursor Mode (In-App)",
                    subtitle = "Docked control chip lets you pause AI immediately without blocking Settings",
                    checked = manualCursorMode,
                    onCheckedChange = onToggleManualCursorMode
                )
            }

            // 6. Camera Vision
            LuxurySectionCard(
                index = "6",
                title = "Camera Vision",
                subtitle = "ছবি তুলে সত্যনিষ্ঠ Gemini বিশ্লেষণ",
                accent = palette.accent,
                iconKind = SettingsIconKind.CAMERA
            ) {
                SettingsActionRow(label = "Open Camera Vision", value = "Launch", onClick = onOpenCameraVision)
                HairlineDivider()
                SettingsToggleRow(
                    label = "Start With Front Camera",
                    subtitle = "Opens selfie lens by default instead of rear camera",
                    checked = cameraUseFrontDefault,
                    onCheckedChange = onToggleCameraUseFrontDefault
                )
                HairlineDivider()
                Text(
                    text = CameraVisionPolicy.PRIVACY_NOTICE,
                    style = JarvisTypography.caption,
                    color = palette.secondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // 7. Permissions & Privacy
            LuxurySectionCard(
                index = "7",
                title = "Permissions & Privacy",
                subtitle = "অ্যাক্সেসিবিলিটি, ক্যামেরা, মাইক ও নিরাপত্তা",
                accent = palette.emerald,
                iconKind = SettingsIconKind.PRIVACY,
                trailingStatus = if (accessibilityConnected) "Active" else if (accessibilitySettingsOn) "Connecting" else "Review",
                expanded = openPermissions,
                onToggleExpanded = { openPermissions = !openPermissions }
            ) {
                SettingsActionRow(
                    label = "Phone Control (Accessibility)",
                    value = when {
                        accessibilityConnected -> "CONNECTED"
                        accessibilitySettingsOn -> "CONNECTING"
                        else -> "OFF"
                    },
                    onClick = onOpenPhoneControlExplainer
                )
                HairlineDivider()
                SettingsInfoRow(label = "Microphone Permission", value = if (micGranted) "Granted" else "Not granted")
                HairlineDivider()
                SettingsInfoRow(label = "Camera Permission", value = if (cameraGranted) "Granted" else "Not granted")
                HairlineDivider()
                SettingsActionRow(label = "Security Center (PIN & Biometric)", value = "Open", onClick = onOpenSecurityCenter)
                HairlineDivider()
                SettingsToggleRow(
                    label = "Always Confirm Actions",
                    subtitle = if (confirmRoutineActions) "Asks before every tap, open & scroll" else "Smart · confirms calls & sensitive actions",
                    checked = confirmRoutineActions,
                    onCheckedChange = onToggleConfirmRoutineActions
                )
            }

            // 8. Memory & Personalization
            LuxurySectionCard(
                index = "8",
                title = "Memory & Personalization",
                subtitle = "আপনার অনুমোদিত মেমরি ও গোপনীয়তা",
                accent = palette.lavender,
                iconKind = SettingsIconKind.MEMORY
            ) {
                SettingsActionRow(
                    label = "Memory & Privacy",
                    value = if (memoryEnabled) "ON" else "OFF",
                    onClick = onOpenMemoryPrivacy
                )
            }

            // 9. Integrations
            LuxurySectionCard(
                index = "9",
                title = "Integrations",
                subtitle = "এক্সটার্নাল সার্ভিস ও AI ব্রাউজার",
                accent = palette.cyan,
                iconKind = SettingsIconKind.INTEGRATIONS
            ) {
                SettingsActionRow(
                    label = "Integration Manager",
                    value = "${integrationSummary.connectedCount} / ${integrationSummary.total}",
                    onClick = onOpenIntegrationManager
                )
                HairlineDivider()
                SettingsActionRow(label = "Open AI Browser", value = "Launch", onClick = onOpenBrowser)
                HairlineDivider()
                SettingsActionRow(label = "Recent Activity", value = "Last 50", onClick = onOpenRecentActivity)
            }

            // 10. Appearance & Accessibility
            LuxurySectionCard(
                index = "10",
                title = "Appearance & Accessibility",
                subtitle = "থিম মোড, ক্যারেক্টার সিন ও মোশন",
                accent = palette.accent,
                iconKind = SettingsIconKind.APPEARANCE,
                expanded = openAppearance,
                onToggleExpanded = { openAppearance = !openAppearance }
            ) {
                Spacer(Modifier.height(4.dp))
                MirahThemeModeSelector(
                    selectedMode = themeMode,
                    onSelectMode = onSelectThemeMode
                )
                Spacer(Modifier.height(6.dp))
                HairlineDivider()
                SettingsActionRow(label = "Character Theme", value = sceneThemeTitle, onClick = onOpenThemePicker)
                HairlineDivider()
                SettingsToggleRow(
                    label = "Reduced Motion",
                    subtitle = "Minimizes continuous animations for comfort & battery",
                    checked = reducedMotion,
                    onCheckedChange = onToggleReducedMotion
                )
            }

            // 11. About & Diagnostics
            LuxurySectionCard(
                index = "11",
                title = "About & Diagnostics",
                subtitle = "Mirah AI v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                accent = palette.secondary,
                iconKind = SettingsIconKind.ABOUT,
                expanded = openDiagnostics,
                onToggleExpanded = { openDiagnostics = !openDiagnostics }
            ) {
                SettingsInfoRow(label = "Voice Engine State", value = voiceSubtitleState.diagnosticState.name)
                HairlineDivider()
                SettingsInfoRow(label = "Active Speech Output", value = voiceSubtitleState.activeEngine.name)
                HairlineDivider()
                SettingsInfoRow(label = "Last Voice Status", value = voiceSubtitleState.errorReason.ifBlank { "Healthy" })
                HairlineDivider()
                SettingsInfoRow(
                    label = "Accessibility Service",
                    value = when {
                        accessibilityConnected -> "Connected"
                        accessibilitySettingsOn -> "Enabled (connecting…)"
                        else -> "Off"
                    }
                )
                HairlineDivider()
                SettingsInfoRow(
                    label = "AI Provider Key",
                    value = if (maskedApiKey == "not set") "Not set" else "Configured"
                )
                HairlineDivider()
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(AssistantIdentity.DEFAULT.brandName, style = JarvisTypography.sectionTitle, color = palette.primary)
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${AssistantIdentity.DEFAULT.packageName}",
                        style = JarvisTypography.bodyMuted,
                        color = palette.secondary
                    )
                    Text(
                        text = "Personal AI companion with natural voice, camera vision, real Mirah AirMouse, and device-local privacy.",
                        style = JarvisTypography.caption,
                        color = palette.muted
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}

private enum class SettingsIconKind {
    PROFILE, PERSONA, VOICE, LANGUAGE, CURSOR, CAMERA, PRIVACY, MEMORY, INTEGRATIONS, APPEARANCE, ABOUT
}

@Composable
private fun LuxurySectionCard(
    index: String,
    title: String,
    subtitle: String,
    accent: Color,
    iconKind: SettingsIconKind,
    trailingStatus: String? = null,
    expanded: Boolean = true,
    onToggleExpanded: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    MirahGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        contentPadding = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onToggleExpanded != null) Modifier.clickable(role = Role.Button, onClick = onToggleExpanded)
                        else Modifier
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsIconBadge(kind = iconKind, accent = accent)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "$index · $title",
                        color = palette.primary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = palette.secondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!trailingStatus.isNullOrBlank()) {
                    LuxuryStatusChip(label = trailingStatus, tint = accent)
                }
                if (onToggleExpanded != null) {
                    Text(
                        text = if (expanded) "−" else "+",
                        color = palette.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                ) {
                    HairlineDivider()
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(kind: SettingsIconKind, accent: Color) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val s = size.minDimension
            val st = Stroke(width = s * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (kind) {
                SettingsIconKind.PROFILE -> {
                    drawCircle(accent, radius = s * 0.20f, center = Offset(s * 0.5f, s * 0.30f), style = st)
                    drawPath(
                        Path().apply {
                            moveTo(s * 0.18f, s * 0.84f)
                            cubicTo(s * 0.18f, s * 0.58f, s * 0.82f, s * 0.58f, s * 0.82f, s * 0.84f)
                        },
                        color = accent,
                        style = st
                    )
                }
                SettingsIconKind.PERSONA -> {
                    val p = Path().apply {
                        moveTo(s * 0.5f, s * 0.12f)
                        lineTo(s * 0.62f, s * 0.38f)
                        lineTo(s * 0.90f, s * 0.5f)
                        lineTo(s * 0.62f, s * 0.62f)
                        lineTo(s * 0.5f, s * 0.88f)
                        lineTo(s * 0.38f, s * 0.62f)
                        lineTo(s * 0.10f, s * 0.5f)
                        lineTo(s * 0.38f, s * 0.38f)
                        close()
                    }
                    drawPath(p, color = accent, style = st)
                }
                SettingsIconKind.VOICE -> {
                    drawLine(accent, Offset(s * 0.20f, s * 0.42f), Offset(s * 0.20f, s * 0.58f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.40f, s * 0.24f), Offset(s * 0.40f, s * 0.76f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.60f, s * 0.16f), Offset(s * 0.60f, s * 0.84f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.80f, s * 0.36f), Offset(s * 0.80f, s * 0.64f), st.width, StrokeCap.Round)
                }
                SettingsIconKind.LANGUAGE -> {
                    drawCircle(accent, radius = s * 0.38f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                    drawLine(accent, Offset(s * 0.14f, s * 0.5f), Offset(s * 0.86f, s * 0.5f), st.width * 0.8f)
                    drawLine(accent, Offset(s * 0.5f, s * 0.12f), Offset(s * 0.5f, s * 0.88f), st.width * 0.8f)
                }
                SettingsIconKind.CURSOR -> {
                    val arrow = Path().apply {
                        moveTo(s * 0.22f, s * 0.14f)
                        lineTo(s * 0.22f, s * 0.82f)
                        lineTo(s * 0.42f, s * 0.64f)
                        lineTo(s * 0.56f, s * 0.88f)
                        lineTo(s * 0.66f, s * 0.82f)
                        lineTo(s * 0.52f, s * 0.58f)
                        lineTo(s * 0.80f, s * 0.54f)
                        close()
                    }
                    drawPath(arrow, color = accent, style = st)
                }
                SettingsIconKind.CAMERA -> {
                    drawCircle(accent, radius = s * 0.19f, center = Offset(s * 0.5f, s * 0.54f), style = st)
                    val box = Path().apply {
                        moveTo(s * 0.14f, s * 0.32f)
                        lineTo(s * 0.32f, s * 0.32f)
                        lineTo(s * 0.40f, s * 0.20f)
                        lineTo(s * 0.60f, s * 0.20f)
                        lineTo(s * 0.68f, s * 0.32f)
                        lineTo(s * 0.86f, s * 0.32f)
                        lineTo(s * 0.86f, s * 0.80f)
                        lineTo(s * 0.14f, s * 0.80f)
                        close()
                    }
                    drawPath(box, color = accent, style = st)
                }
                SettingsIconKind.PRIVACY -> {
                    val shield = Path().apply {
                        moveTo(s * 0.5f, s * 0.12f)
                        lineTo(s * 0.82f, s * 0.26f)
                        lineTo(s * 0.82f, s * 0.54f)
                        cubicTo(s * 0.82f, s * 0.72f, s * 0.64f, s * 0.84f, s * 0.5f, s * 0.90f)
                        cubicTo(s * 0.36f, s * 0.84f, s * 0.18f, s * 0.72f, s * 0.18f, s * 0.54f)
                        lineTo(s * 0.18f, s * 0.26f)
                        close()
                    }
                    drawPath(shield, color = accent, style = st)
                }
                SettingsIconKind.MEMORY -> {
                    drawCircle(accent, radius = s * 0.34f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                    drawCircle(accent, radius = s * 0.10f, center = Offset(s * 0.5f, s * 0.5f))
                }
                SettingsIconKind.INTEGRATIONS -> {
                    drawCircle(accent, radius = s * 0.14f, center = Offset(s * 0.26f, s * 0.26f), style = st)
                    drawCircle(accent, radius = s * 0.14f, center = Offset(s * 0.74f, s * 0.26f), style = st)
                    drawCircle(accent, radius = s * 0.14f, center = Offset(s * 0.50f, s * 0.74f), style = st)
                    drawLine(accent, Offset(s * 0.36f, s * 0.34f), Offset(s * 0.45f, s * 0.62f), st.width * 0.9f)
                    drawLine(accent, Offset(s * 0.64f, s * 0.34f), Offset(s * 0.55f, s * 0.62f), st.width * 0.9f)
                }
                SettingsIconKind.APPEARANCE -> {
                    drawCircle(accent, radius = s * 0.22f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                    drawLine(accent, Offset(s * 0.5f, s * 0.10f), Offset(s * 0.5f, s * 0.20f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.5f, s * 0.80f), Offset(s * 0.5f, s * 0.90f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.10f, s * 0.5f), Offset(s * 0.20f, s * 0.5f), st.width, StrokeCap.Round)
                    drawLine(accent, Offset(s * 0.80f, s * 0.5f), Offset(s * 0.90f, s * 0.5f), st.width, StrokeCap.Round)
                }
                SettingsIconKind.ABOUT -> {
                    drawCircle(accent, radius = s * 0.38f, center = Offset(s * 0.5f, s * 0.5f), style = st)
                    drawLine(accent, Offset(s * 0.5f, s * 0.44f), Offset(s * 0.5f, s * 0.70f), st.width, StrokeCap.Round)
                    drawCircle(accent, radius = s * 0.06f, center = Offset(s * 0.5f, s * 0.30f))
                }
            }
        }
    }
}

@Composable
private fun LuxuryStatusChip(label: String, tint: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(JarvisRadii.pill))
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(JarvisRadii.pill))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsExpandHeader(
    label: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = palette.primary,
            modifier = Modifier.weight(1f).padding(end = 10.dp)
        )
        Text(
            text = "$summary  ${if (expanded) "▲" else "▼"}",
            style = JarvisTypography.caption.copy(fontWeight = FontWeight.Bold),
            color = palette.accent
        )
    }
}

@Composable
private fun SettingsInfoRow(
    label: String,
    value: String
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            color = palette.primary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Text(
            text = value,
            style = JarvisTypography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = palette.secondary
        )
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
            color = palette.primary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                style = JarvisTypography.label,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = "›", color = palette.muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = JarvisTypography.bodyLight.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                color = palette.primary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = JarvisTypography.caption,
                    color = palette.secondary,
                    lineHeight = 15.sp
                )
            }
        }
        MonochromeSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
