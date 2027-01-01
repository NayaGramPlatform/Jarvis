package org.nayagram.mirahai.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.audio.SoundCategory
import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.ThemeMode
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.MirahThemeModeSelector
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import org.nayagram.mirahai.vision.CameraVisionPolicy
import org.nayagram.mirahai.voice.VoiceSessionManager

/**
 * Phase 13 Premium 11-Section Control Center (Light Mode First, zero dead toggles).
 *
 * Sections:
 * 1. Appearance
 * 2. Voice & Personas
 * 3. AI Model & Connection
 * 4. Camera & Vision
 * 5. Cursor & Computer Use
 * 6. Permissions & Privacy
 * 7. Memory
 * 8. Notifications & Sounds
 * 9. Security
 * 10. Diagnostics
 * 11. About Mirah AI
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
    var accessibilityOn by remember {
        mutableStateOf(JarvisAccessibilityService.isEnabled(context))
    }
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
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
                cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val integrationSummary = remember {
        ExternalIntegrationManager.statusSummary(ExternalIntegrationCatalog.all())
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsTopBar(title = "Settings", backLabel = "Done", onBack = onBack)

            // Welcome Banner Card
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp,
                elevation = 8.dp
            ) {
                Text("Control Center", style = JarvisTypography.caption, color = palette.accent)
                Spacer(Modifier.height(4.dp))
                Text("Make Mirah AI yours", style = JarvisTypography.titleLight.copy(fontSize = 22.sp), color = palette.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Personalize appearance, voice delivery, camera vision, cursor control, privacy, and diagnostics.",
                    style = JarvisTypography.bodyMuted,
                    color = palette.secondary
                )
            }

            // 1. Appearance
            MirahSectionHeader(title = "Appearance", subtitle = "Choose your preferred visual polarity and character scene.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MirahThemeModeSelector(
                        selectedMode = themeMode,
                        onSelectMode = onSelectThemeMode
                    )
                    HairlineDivider()
                    SettingsActionRow(label = "Character Theme", value = sceneThemeTitle, onClick = onOpenThemePicker)
                    HairlineDivider()
                    SettingsActionRow(label = "Home Dashboard Layout", value = "Customize", onClick = onOpenDashboardCustomize)
                    HairlineDivider()
                    SettingsToggleRow(
                        label = "Reduced Motion",
                        subtitle = "Minimizes continuous animations for comfort & battery",
                        checked = reducedMotion,
                        onCheckedChange = onToggleReducedMotion
                    )
                }
            }

            // 2. Voice & Personas
            MirahSectionHeader(title = "Voice & Personas", subtitle = "All three personas share identical intelligence, tools, and vision.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsActionRow(label = "Assistant Character", value = selectedPersona.displayName, onClick = onOpenPersonaPicker)
                    HairlineDivider()
                    SettingsActionRow(label = "Voice", value = selectedVoice, onClick = onOpenVoicePicker)
                    HairlineDivider()
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Voice Delivery Mode",
                            style = JarvisTypography.bodyLight.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            color = palette.primary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = mode.displayLabel,
                                        color = if (selected) androidx.compose.ui.graphics.Color.White else palette.primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    HairlineDivider()
                    SettingsActionRow(label = "Language", value = MemoryPolicy.languageDisplayLabel(selectedLanguage), onClick = onCycleLanguage)
                    HairlineDivider()
                    SettingsToggleRow(label = "Wake Word", checked = wakeWordEnabled, onCheckedChange = onToggleWakeWord)
                    HairlineDivider()
                    SettingsActionRow(label = "Profile & AI Skills", value = "Open", onClick = onOpenProfile)
                }
            }

            // 3. AI Model & Connection
            MirahSectionHeader(title = "AI Model & Connection")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsActionRow(label = "API Key (Voice & Vision)", value = maskedApiKey, onClick = onOpenApiKey)
                    HairlineDivider()
                    SettingsToggleRow(
                        label = "Firebase Live (Beta)",
                        subtitle = if (useFirebaseLiveVoice) "Auto-falls back to saved API key if unavailable" else "Off (recommended) · uses your saved API key",
                        checked = useFirebaseLiveVoice,
                        onCheckedChange = onToggleFirebaseLiveVoice
                    )
                    HairlineDivider()
                    SettingsActionRow(label = "Capability Dashboard", value = "View", onClick = onOpenCapabilityDashboard)
                }
            }

            // 4. Camera & Vision
            MirahSectionHeader(title = "Camera & Vision")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsActionRow(label = "Open AI Browser", value = "Launch", onClick = onOpenBrowser)
                    HairlineDivider()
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
            }

            // 5. Cursor & Computer Use
            MirahSectionHeader(title = "Cursor & Computer Use")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsActionRow(
                        label = "Mirah AirMouse",
                        value = airMouseThemeLabel,
                        onClick = onOpenAirMouse
                    )
                    HairlineDivider()
                    SettingsToggleRow(
                        label = "Manual Cursor Mode",
                        subtitle = "Drag the pointer to pause AI immediately with Resume AI & Stop controls",
                        checked = manualCursorMode,
                        onCheckedChange = onToggleManualCursorMode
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
                        label = "Cursor Click Sound",
                        subtitle = "Subtle audio tick when the AI pointer invokes a real tap",
                        checked = cursorSoundEnabled,
                        onCheckedChange = onToggleCursorSound
                    )
                    HairlineDivider()
                    SettingsToggleRow(
                        label = "Floating Cursor Over Apps",
                        subtitle = "Uses your authorized Accessibility Service to show pointer over supported apps",
                        checked = floatingCursorEnabled,
                        onCheckedChange = onToggleFloatingCursor
                    )
                }
            }

            // 6. Permissions & Privacy
            MirahSectionHeader(title = "Permissions & Privacy")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsActionRow(
                        label = "Phone Control (Accessibility)",
                        value = if (accessibilityOn) "ON" else "OFF",
                        onClick = onOpenPhoneControlExplainer
                    )
                    HairlineDivider()
                    SettingsInfoRow(label = "Microphone Permission", value = if (micGranted) "Granted" else "Not granted")
                    HairlineDivider()
                    SettingsInfoRow(label = "Camera Permission", value = if (cameraGranted) "Granted" else "Not granted")
                    HairlineDivider()
                    SettingsActionRow(
                        label = "Integration Manager",
                        value = "${integrationSummary.connectedCount} / ${integrationSummary.total}",
                        onClick = onOpenIntegrationManager
                    )
                    HairlineDivider()
                    SettingsActionRow(label = "Recent Activity", value = "Last 50", onClick = onOpenRecentActivity)
                }
            }

            // 7. Memory
            MirahSectionHeader(title = "Memory")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                SettingsActionRow(
                    label = "Memory & Privacy",
                    value = if (memoryEnabled) "ON" else "OFF",
                    onClick = onOpenMemoryPrivacy
                )
            }

            // 8. Notifications & Sounds
            MirahSectionHeader(title = "Notifications & Sounds", subtitle = "Control robotic cues, boot audio, and per-category volume.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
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
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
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
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                                }
                            }
                        }
                    }
                }
            }

            // 9. Security
            MirahSectionHeader(title = "Security")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsActionRow(label = "Security Center (PIN & Biometric)", value = "Open", onClick = onOpenSecurityCenter)
                    HairlineDivider()
                    SettingsToggleRow(
                        label = "Always Confirm Actions",
                        subtitle = if (confirmRoutineActions) "Asks before every tap, open & scroll" else "Smart · confirms calls & sensitive actions",
                        checked = confirmRoutineActions,
                        onCheckedChange = onToggleConfirmRoutineActions
                    )
                }
            }

            // 10. Diagnostics
            MirahSectionHeader(title = "Diagnostics", subtitle = "Live subsystem status for voice, vision, and automation.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column {
                    SettingsInfoRow(
                        label = "Voice Engine State",
                        value = voiceSubtitleState.diagnosticState.name
                    )
                    HairlineDivider()
                    SettingsInfoRow(
                        label = "Active Speech Output",
                        value = voiceSubtitleState.activeEngine.name
                    )
                    HairlineDivider()
                    SettingsInfoRow(
                        label = "Last Voice Status",
                        value = voiceSubtitleState.errorReason.ifBlank { "Healthy" }
                    )
                    HairlineDivider()
                    SettingsInfoRow(
                        label = "Accessibility Service",
                        value = if (accessibilityOn) "Connected" else "Off"
                    )
                    HairlineDivider()
                    SettingsInfoRow(
                        label = "AI Provider Key",
                        value = if (maskedApiKey == "not set") "Not set" else "Configured"
                    )
                }
            }

            // 11. About Mirah AI
            MirahSectionHeader(title = "About Mirah AI")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(AssistantIdentity.DEFAULT.brandName, style = JarvisTypography.sectionTitle, color = palette.primary)
                    Text(
                        text = "Version ${AssistantIdentity.DEFAULT.versionName} (26) · ${AssistantIdentity.DEFAULT.packageName}",
                        style = JarvisTypography.bodyMuted,
                        color = palette.secondary
                    )
                    Text(
                        text = "Your personal AI companion with natural voice, camera vision, human-controlled cursor, and device-local privacy.",
                        style = JarvisTypography.caption,
                        color = palette.muted
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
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
            style = JarvisTypography.bodyLight.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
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
            style = JarvisTypography.bodyLight.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = palette.primary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Text(
            text = value,
            style = JarvisTypography.label,
            color = palette.accent
        )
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
                style = JarvisTypography.bodyLight.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                color = palette.primary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = JarvisTypography.caption, color = palette.secondary)
            }
        }
        MonochromeSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
