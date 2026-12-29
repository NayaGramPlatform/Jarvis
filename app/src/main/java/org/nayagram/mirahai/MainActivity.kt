package org.nayagram.mirahai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.nayagram.mirahai.agent.AgentActionConfirmationDialog
import org.nayagram.mirahai.firebase.MirahFirebase
import org.nayagram.mirahai.ui.chat.FirebaseChatScreen
import org.nayagram.mirahai.service.JarvisController
import org.nayagram.mirahai.ui.home.HomeScreen
import org.nayagram.mirahai.ui.home.MirahSplashOverlay
import org.nayagram.mirahai.ui.memory.NeuralBrainScreen
import org.nayagram.mirahai.ui.settings.AccessibilityExplainerView
import org.nayagram.mirahai.ui.settings.CapabilityDashboardScreen
import org.nayagram.mirahai.ui.settings.IntegrationManagerScreen
import org.nayagram.mirahai.ui.settings.RecentActivityScreen
import org.nayagram.mirahai.ui.settings.ApiKeyEntryView
import org.nayagram.mirahai.ui.settings.AssistantPickerScreen
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.ChatHistoryStore
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.ui.settings.MemoryPrivacyScreen
import org.nayagram.mirahai.ui.settings.SettingsScreen
import org.nayagram.mirahai.ui.settings.ThemePickerScreen
import org.nayagram.mirahai.ui.settings.VoicePickerScreen
import org.nayagram.mirahai.ui.theme.JarvisTheme
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

class MainActivity : ComponentActivity() {

    private enum class Route {
        HOME,
        CHAT,
        SETTINGS,
        API_KEY,
        VOICE_PICKER,
        ASSISTANT_PICKER,
        THEME_PICKER,
        NEURAL_BRAIN,
        MEMORY_PRIVACY,
        ACCESSIBILITY_EXPLAINER,
        CAPABILITY_DASHBOARD,
        INTEGRATION_MANAGER,
        RECENT_ACTIVITY
    }

    private lateinit var controller: JarvisController
    private var showBatteryPrompt by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        controller.syncWakeWordServiceState()
        maybeShowBatteryPrompt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Install the build-appropriate App Check provider before Firebase AI requests.
        // This is a no-op when the developer has not added google-services.json yet.
        MirahFirebase.initialize(applicationContext)
        controller = JarvisController.getInstance(applicationContext)
        requestStartupPermissions()

        setContent {
            val isDark by controller.prefs.isDarkThemeFlow.collectAsState()
            val sceneTheme by controller.prefs.sceneThemeFlow.collectAsState()
            val orbState by controller.orbState.collectAsState()
            val liveVoiceState by controller.liveVoiceState.collectAsState()
            val phoneTaskRunning by controller.phoneTaskRunning.collectAsState()
            val audioLevel by controller.audioLevel.collectAsState()
            val hasApiKey by controller.prefs.hasApiKeyFlow.collectAsState()
            val useFirebaseLiveVoice by controller.prefs.useFirebaseLiveVoiceFlow.collectAsState()
            val maskedKey by controller.prefs.maskedApiKeyFlow.collectAsState()
            val selectedVoice by controller.prefs.voiceFlow.collectAsState()
            val selectedPersona by controller.prefs.personaFlow.collectAsState()
            val confirmRoutineActions by controller.prefs.confirmRoutineActionsFlow.collectAsState()
            val wakeWordEnabled by controller.prefs.wakeWordEnabledFlow.collectAsState()
            val selectedLanguage by controller.prefs.languageFlow.collectAsState()
            val memoryStore = remember { MirahMemoryStore(applicationContext) }
            val historyStore = remember { ChatHistoryStore(applicationContext) }
            val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
            val memoryNotes by memoryStore.notesFlow.collectAsState()
            val sfxEnabled by controller.prefs.sfxEnabledFlow.collectAsState()
            val sfxVolume by controller.prefs.sfxVolumeFlow.collectAsState()
            val bootSequenceEnabled by controller.prefs.bootSequenceEnabledFlow.collectAsState()
            val bootSoundEnabled by controller.prefs.bootSoundEnabledFlow.collectAsState()
            val reducedMotion by controller.prefs.reducedMotionFlow.collectAsState()
            val transientError by controller.transientError.collectAsState()
            val pendingActionApproval by controller.pendingActionApproval.collectAsState()

            var route by remember { mutableStateOf(Route.HOME) }
            var showSplash by remember { mutableStateOf(controller.prefs.isBootSequenceEnabled()) }

            BackHandler(enabled = route != Route.HOME) {
                route = when (route) {
                    Route.API_KEY, Route.VOICE_PICKER, Route.ASSISTANT_PICKER, Route.MEMORY_PRIVACY, Route.ACCESSIBILITY_EXPLAINER, Route.CAPABILITY_DASHBOARD, Route.INTEGRATION_MANAGER, Route.RECENT_ACTIVITY -> Route.SETTINGS
                    Route.CHAT, Route.SETTINGS, Route.THEME_PICKER, Route.NEURAL_BRAIN -> Route.HOME
                    Route.HOME -> Route.HOME
                }
            }

            JarvisTheme(isDark = isDark, forceDarkSystemBars = showSplash || route == Route.HOME || route == Route.THEME_PICKER) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(180))
                        },
                        label = "mirah_nav"
                    ) { currentRoute ->
                        when (currentRoute) {
                            Route.CHAT -> FirebaseChatScreen(
                                prefs = controller.prefs,
                                memoryStore = memoryStore,
                                historyStore = historyStore,
                                onBack = { route = Route.HOME }
                            )

                            Route.HOME -> HomeScreen(
                                orbState = orbState,
                                audioLevel = audioLevel,
                                hasApiKey = hasApiKey || useFirebaseLiveVoice,
                                transientError = transientError,
                                onOrbTap = { controller.toggleManualSession() },
                                onOpenSettings = { route = Route.SETTINGS },
                                onOpenChat = { route = Route.CHAT },
                                liveVoiceState = liveVoiceState,
                                phoneTaskRunning = phoneTaskRunning,
                                selectedPersonaName = selectedPersona.displayName,
                                selectedVoice = selectedVoice,
                                sceneTheme = sceneTheme,
                                savedMemoryCount = memoryNotes.size,
                                memoryEnabled = memoryEnabled,
                                onStopSpeaking = { controller.stopSpeaking() },
                                onOpenVoicePicker = { route = Route.VOICE_PICKER },
                                onOpenPersonaPicker = { route = Route.ASSISTANT_PICKER },
                                onOpenIntegrations = { route = Route.INTEGRATION_MANAGER },
                                onOpenThemePicker = { route = Route.THEME_PICKER },
                                onOpenNeuralBrain = { route = Route.NEURAL_BRAIN }
                            )

                            Route.SETTINGS -> SettingsScreen(
                                maskedApiKey = maskedKey,
                                selectedVoice = selectedVoice,
                                selectedPersona = selectedPersona,
                                selectedLanguage = selectedLanguage,
                                memoryEnabled = memoryEnabled,
                                useFirebaseLiveVoice = useFirebaseLiveVoice,
                                confirmRoutineActions = confirmRoutineActions,
                                wakeWordEnabled = wakeWordEnabled,
                                isDarkTheme = isDark,
                                sceneThemeTitle = sceneTheme.title,
                                onBack = { route = Route.HOME },
                                onOpenApiKey = { route = Route.API_KEY },
                                onToggleFirebaseLiveVoice = { enabled ->
                                    controller.prefs.setUseFirebaseLiveVoice(enabled)
                                },
                                onOpenVoicePicker = { route = Route.VOICE_PICKER },
                                onOpenPersonaPicker = { route = Route.ASSISTANT_PICKER },
                                onCycleLanguage = {
                                    val langs = MemoryPolicy.SUPPORTED_LANGUAGES
                                    val next = langs[(langs.indexOf(selectedLanguage) + 1) % langs.size]
                                    controller.prefs.setLanguage(next)
                                },
                                onOpenMemoryPrivacy = { route = Route.MEMORY_PRIVACY },
                                onToggleConfirmRoutineActions = { enabled ->
                                    controller.prefs.setConfirmRoutineActionsEnabled(enabled)
                                },
                                onToggleWakeWord = { enabled ->
                                    controller.prefs.setWakeWordEnabled(enabled)
                                    controller.syncWakeWordServiceState()
                                },
                                onToggleTheme = { dark ->
                                    controller.prefs.setDarkTheme(dark)
                                },
                                onOpenThemePicker = { route = Route.THEME_PICKER },
                                onOpenPhoneControlExplainer = {
                                    route = Route.ACCESSIBILITY_EXPLAINER
                                },
                                onOpenCapabilityDashboard = { route = Route.CAPABILITY_DASHBOARD },
                                onOpenIntegrationManager = { route = Route.INTEGRATION_MANAGER },
                                onOpenRecentActivity = { route = Route.RECENT_ACTIVITY },
                                sfxEnabled = sfxEnabled,
                                sfxVolume = sfxVolume,
                                bootSequenceEnabled = bootSequenceEnabled,
                                bootSoundEnabled = bootSoundEnabled,
                                reducedMotion = reducedMotion,
                                onToggleSfx = { controller.prefs.setSfxEnabled(it) },
                                onChangeSfxVolume = { controller.prefs.setSfxVolume(it) },
                                onToggleBootSequence = { controller.prefs.setBootSequenceEnabled(it) },
                                onToggleBootSound = { controller.prefs.setBootSoundEnabled(it) },
                                onToggleReducedMotion = { controller.prefs.setReducedMotionEnabled(it) },
                                onPreviewSound = { cue -> controller.soundEngine.play(cue, ignoreLiveVoiceGuard = true, preview = true) }
                            )
                            Route.MEMORY_PRIVACY -> MemoryPrivacyScreen(
                                prefs = controller.prefs,
                                memoryStore = memoryStore,
                                historyStore = historyStore,
                                onBack = { route = Route.SETTINGS }
                            )

                            Route.API_KEY -> ApiKeyEntryView(
                                initialKey = controller.prefs.getApiKey().orEmpty(),
                                onSave = { key ->
                                    controller.prefs.setApiKey(key)
                                    route = Route.SETTINGS
                                },
                                onClear = {
                                    controller.prefs.clearApiKey()
                                },
                                onCancel = { route = Route.SETTINGS }
                            )

                            Route.ASSISTANT_PICKER -> AssistantPickerScreen(
                                selectedPersona = selectedPersona,
                                onSelectPersona = { controller.selectAssistantPersona(it) },
                                onBack = { route = Route.SETTINGS }
                            )

                            Route.NEURAL_BRAIN -> NeuralBrainScreen(
                                memoryStore = memoryStore,
                                onBack = { route = Route.HOME }
                            )

                            Route.THEME_PICKER -> ThemePickerScreen(
                                selectedTheme = sceneTheme,
                                isDarkTheme = isDark,
                                onSelectTheme = { picked -> controller.prefs.setSceneTheme(picked) },
                                onToggleDarkMode = { dark -> controller.prefs.setDarkTheme(dark) },
                                onBack = { route = Route.HOME }
                            )

                            Route.VOICE_PICKER -> VoicePickerScreen(
                                prefs = controller.prefs,
                                selectedVoice = selectedVoice,
                                onSelectVoice = { voice -> controller.prefs.setVoice(voice) },
                                onBack = { route = Route.SETTINGS }
                            )

                            Route.ACCESSIBILITY_EXPLAINER -> AccessibilityExplainerView(
                                onBack = { route = Route.SETTINGS }
                            )

                            Route.CAPABILITY_DASHBOARD -> CapabilityDashboardScreen(
                                hasApiKey = hasApiKey,
                                firebaseLiveEnabled = useFirebaseLiveVoice,
                                onBack = { route = Route.SETTINGS }
                            )
                            Route.INTEGRATION_MANAGER -> IntegrationManagerScreen(
                                onBack = { route = Route.SETTINGS }
                            )

                            Route.RECENT_ACTIVITY -> RecentActivityScreen(
                                loadEntries = controller::getRecentToolActivity,
                                onBack = { route = Route.SETTINGS }
                            )
                        }
                    }

                    AgentActionConfirmationDialog(
                        pending = pendingActionApproval,
                        onApprove = controller::approveAction,
                        onCancel = controller::cancelActionApproval
                    )

                    if (showBatteryPrompt) {
                        BatteryExemptionOverlay(
                            onAllow = {
                                controller.prefs.markBatteryPromptShown()
                                showBatteryPrompt = false
                                openBatteryExemptionSettings()
                            },
                            onDismiss = {
                                controller.prefs.markBatteryPromptShown()
                                showBatteryPrompt = false
                            }
                        )
                    }

                    MirahSplashOverlay(
                        visible = showSplash,
                        reducedMotion = reducedMotion,
                        onPlayCue = { cue -> controller.soundEngine.play(cue, ignoreLiveVoiceGuard = true) },
                        onFinished = { showSplash = false }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        controller.syncWakeWordServiceState()
    }

    private fun requestStartupPermissions() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            controller.syncWakeWordServiceState()
            maybeShowBatteryPrompt()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun maybeShowBatteryPrompt() {
        if (!controller.prefs.isWakeWordEnabled() || controller.prefs.hasShownBatteryPrompt()) {
            return
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            showBatteryPrompt = true
        } else {
            controller.prefs.markBatteryPromptShown()
        }
    }

    private fun openBatteryExemptionSettings() {
        // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS is intentionally omitted from the manifest;
        // open the standard system Battery Optimization settings list instead.
        runCatching {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure {
            val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            runCatching { startActivity(appInfo) }
        }
    }
}

@Composable
private fun BatteryExemptionOverlay(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val onePx = with(LocalDensity.current) { 1.toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.88f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .border(onePx, palette.divider)
                .padding(22.dp)
        ) {
            Text(
                text = "background wake word",
                style = JarvisTypography.statusMono,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Allow unrestricted battery use so Mirah AI can keep listening for \"Hey Mirah\" when the screen is off. You can change this anytime in system settings.",
                style = JarvisTypography.bodyLight,
                color = palette.secondary
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                        .semantics { contentDescription = "Dismiss battery optimization prompt" }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "later",
                        style = JarvisTypography.statusMono,
                        color = palette.secondary
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onAllow
                        )
                        .semantics { contentDescription = "Open battery optimization settings" }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "allow",
                        style = JarvisTypography.statusMono,
                        color = palette.primary
                    )
                }
            }
        }
    }
}
