package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.audio.SoundCategory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/** Full-screen Mirah AI settings with accessible rows separated by subtle hairlines. */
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
    onPreviewSound: (RoboticSoundCue) -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "settings", backLabel = "done", onBack = onBack)
        Spacer(modifier = Modifier.height(12.dp))
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(palette.surface, RoundedCornerShape(22.dp))
                .border(1.dp, palette.divider, RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Text("MIRAH CONTROL CENTER", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Make Mirah yours.", style = JarvisTypography.titleLight.copy(fontSize = 22.sp), color = palette.primary)
            Spacer(modifier = Modifier.height(5.dp))
            Text("Manage your voice, assistant, privacy and device experience.", style = JarvisTypography.bodyLight.copy(fontSize = 13.sp), color = palette.secondary)
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text("AI EXPERIENCE", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
        Spacer(modifier = Modifier.height(4.dp))
        HairlineDivider()
        SettingsActionRow(
            label = "api key (live voice)",
            value = maskedApiKey,
            onClick = onOpenApiKey
        )
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleFirebaseLiveVoice(!useFirebaseLiveVoice) }
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "firebase live (beta)",
                    style = JarvisTypography.bodyLight,
                    color = palette.primary
                )
                Text(
                    text = if (useFirebaseLiveVoice) "beta · auto-falls back to API key if unavailable" else "off (recommended) · uses your saved API key",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                    color = palette.secondary
                )
            }
            MonochromeSwitch(
                checked = useFirebaseLiveVoice,
                onCheckedChange = onToggleFirebaseLiveVoice
            )
        }
        HairlineDivider()
        SettingsActionRow(
            label = "voice",
            value = selectedVoice.lowercase(),
            onClick = onOpenVoicePicker
        )
        HairlineDivider()
        SettingsActionRow(
            label = "assistant",
            value = selectedPersona.displayName.lowercase(),
            onClick = onOpenPersonaPicker
        )
        HairlineDivider()
        SettingsActionRow(
            label = "language",
            value = MemoryPolicy.languageDisplayLabel(selectedLanguage),
            onClick = onCycleLanguage
        )
        HairlineDivider()
        Text("PRIVACY & DEVICE", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        SettingsActionRow(
            label = "memory & privacy",
            value = if (memoryEnabled) "on" else "off",
            onClick = onOpenMemoryPrivacy
        )
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleWakeWord(!wakeWordEnabled) }
                .padding(vertical = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "wake word",
                style = JarvisTypography.bodyLight,
                color = palette.primary
            )
            MonochromeSwitch(
                checked = wakeWordEnabled,
                onCheckedChange = onToggleWakeWord
            )
        }
        HairlineDivider()
        SettingsActionRow(
            label = "character theme",
            value = sceneThemeTitle,
            onClick = onOpenThemePicker
        )
        HairlineDivider()
        SettingsActionRow(
            label = "interface mode",
            value = if (isDarkTheme) "navy dark" else "white",
            onClick = { onToggleTheme(!isDarkTheme) }
        )
        HairlineDivider()
        SettingsActionRow(
            label = "phone control",
            value = if (accessibilityOn) "on" else "off",
            onClick = onOpenPhoneControlExplainer
        )
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleConfirmRoutineActions(!confirmRoutineActions) }
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "always confirm actions",
                    style = JarvisTypography.bodyLight,
                    color = palette.primary
                )
                Text(
                    text = if (confirmRoutineActions) "on · asks before every tap, open & scroll" else "off (smart) · confirms only calls & risky taps",
                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                    color = palette.secondary
                )
            }
            MonochromeSwitch(
                checked = confirmRoutineActions,
                onCheckedChange = onToggleConfirmRoutineActions
            )
        }
        HairlineDivider()
        val integrationSummary = remember {
            ExternalIntegrationManager.statusSummary(ExternalIntegrationCatalog.all())
        }
        SettingsActionRow(
            label = "capability dashboard",
            value = "view status",
            onClick = onOpenCapabilityDashboard
        )
        HairlineDivider()
        SettingsActionRow(
            label = "integration manager",
            value = "${integrationSummary.connectedCount} / ${integrationSummary.total} connected",
            onClick = onOpenIntegrationManager
        )
        HairlineDivider()
        SettingsActionRow(
            label = "recent activity",
            value = "last 50 actions",
            onClick = onOpenRecentActivity
        )
        HairlineDivider()
        Spacer(Modifier.height(10.dp))
        Text(
            text = "ROBOTIC AUDIO & BOOT",
            style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.4.sp),
            color = palette.cyan
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleSfx(!sfxEnabled) }
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "sound effects", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = sfxEnabled, onCheckedChange = onToggleSfx)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleBootSequence(!bootSequenceEnabled) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "startup boot sequence", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = bootSequenceEnabled, onCheckedChange = onToggleBootSequence)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleBootSound(!bootSoundEnabled) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "startup boot audio", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = bootSoundEnabled, onCheckedChange = onToggleBootSound)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleReducedMotion(!reducedMotion) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "reduced motion", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = reducedMotion, onCheckedChange = onToggleReducedMotion)
        }
        SettingsActionRow(label = "profile, api vault & ai skills", value = "open", onClick = onOpenProfile)
        HairlineDivider()
        SettingsActionRow(label = "security center (pin & biometric)", value = "open", onClick = onOpenSecurityCenter)
        HairlineDivider()
        SettingsActionRow(label = "home dashboard layout", value = "customize", onClick = onOpenDashboardCustomize)
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggleSfxMuted(!sfxMuted) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "mute all robotic audio", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = sfxMuted, onCheckedChange = onToggleSfxMuted)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggleButtonSounds(!buttonSoundsEnabled) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "button & navigation sounds", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = buttonSoundsEnabled, onCheckedChange = onToggleButtonSounds)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggleNotificationSounds(!notificationSoundsEnabled) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "notification & status sounds", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = notificationSoundsEnabled, onCheckedChange = onToggleNotificationSounds)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggleVoiceSounds(!voiceSoundsEnabled) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "voice assistant cue sounds", style = JarvisTypography.bodyLight, color = palette.primary)
            MonochromeSwitch(checked = voiceSoundsEnabled, onCheckedChange = onToggleVoiceSounds)
        }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("master sound volume", style = JarvisTypography.bodyLight, color = palette.primary)
                Text("${(sfxVolume * 100).toInt()}%", style = JarvisTypography.statusMono, color = palette.cyan)
            }
            Slider(
                value = sfxVolume,
                onValueChange = onChangeSfxVolume,
                colors = SliderDefaults.colors(
                    thumbColor = palette.cyan,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.divider
                )
            )
            listOf(
                Triple(SoundCategory.STARTUP, "startup volume", startupVolume),
                Triple(SoundCategory.BUTTON, "button volume", buttonVolume),
                Triple(SoundCategory.NOTIFICATION, "notification volume", notificationVolume),
                Triple(SoundCategory.VOICE, "voice cue volume", voiceVolume)
            ).forEach { (cat, label, vol) ->
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, style = JarvisTypography.statusMono.copy(fontSize = 10.sp), color = palette.secondary)
                    Text("${(vol * 100).toInt()}%", style = JarvisTypography.statusMono.copy(fontSize = 10.sp), color = palette.cyan)
                }
                Slider(
                    value = vol,
                    onValueChange = { onChangeCategoryVolume(cat, it) },
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.cyan,
                        inactiveTrackColor = palette.divider
                    )
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                RoboticSoundCue.POWER_ON to "Power",
                RoboticSoundCue.AI_CORE_ACTIVATION to "Core",
                RoboticSoundCue.SCANNER to "Scan",
                RoboticSoundCue.SUCCESS to "Ready",
                RoboticSoundCue.RECOVERY_DONE to "Recover",
                RoboticSoundCue.SHUTDOWN to "Off"
            ).forEach { (cue, label) ->
                Text(
                    text = label,
                    style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.4.sp),
                    color = palette.cyan,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onPreviewSound(cue) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
        HairlineDivider()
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
                onClick = onClick
            )
            .padding(vertical = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = JarvisTypography.bodyLight,
            color = palette.primary
        )
        Text(
            text = value,
            style = JarvisTypography.statusMono,
            color = palette.accent
        )
    }
}
