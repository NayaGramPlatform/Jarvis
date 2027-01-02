package org.nayagram.mirahai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.os.PowerManager
import android.provider.Settings
import androidx.fragment.app.FragmentActivity
import org.nayagram.mirahai.security.BiometricHelper
import org.nayagram.mirahai.ui.profile.ApiVaultScreen
import org.nayagram.mirahai.ui.profile.ProfileOverviewScreen
import org.nayagram.mirahai.ui.security.AppLockOverlay
import org.nayagram.mirahai.ui.security.SecurityCenterScreen
import org.nayagram.mirahai.ui.settings.DashboardCustomizeScreen
import org.nayagram.mirahai.widget.JarvisWidgetProvider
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
import org.nayagram.mirahai.ui.components.AiActionCursorOverlay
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
import androidx.compose.foundation.isSystemInDarkTheme
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.data.ThemeMode
import org.nayagram.mirahai.ui.settings.MemoryPrivacyScreen
import org.nayagram.mirahai.ui.settings.SettingsScreen
import org.nayagram.mirahai.ui.settings.ThemePickerScreen
import org.nayagram.mirahai.ui.settings.VoicePickerScreen
import org.nayagram.mirahai.ui.theme.JarvisTheme
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

class MainActivity : FragmentActivity() {

    private enum class Route {
        HOME,
        CHAT,
        PROFILE,
        API_VAULT,
        SECURITY_CENTER,
        DASHBOARD_CUSTOMIZE,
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
        RECENT_ACTIVITY,
        CAMERA_VISION,
        BROWSER,
        AIR_MOUSE_SETTINGS
    }

    private lateinit var controller: JarvisController
    private var showBatteryPrompt by mutableStateOf(false)
    private var lastBackgroundAtMs: Long = 0L
    private var pendingLaunchAction by mutableStateOf<String?>(null)
    private var appUnlocked by mutableStateOf(true)
    private var vaultUnlocked by mutableStateOf(false)
    private var mirahSectionUnlocked by mutableStateOf(false)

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
        controller.startNetworkMonitoring()
        pendingLaunchAction = intent?.getStringExtra(JarvisWidgetProvider.EXTRA_LAUNCH_ACTION)
        appUnlocked = !(controller.prefs.isAppLockEnabled() && (controller.prefs.hasPin() || controller.prefs.isBiometricLockEnabled()))
        requestStartupPermissions()

        setContent {
            val themeMode by controller.prefs.themeModeFlow.collectAsState()
            val isDark = themeMode.resolveIsDark(isSystemInDarkTheme())
            val sceneTheme by controller.prefs.sceneThemeFlow.collectAsState()
            val orbState by controller.orbState.collectAsState()
            val liveVoiceState by controller.liveVoiceState.collectAsState()
            val phoneTaskRunning by controller.phoneTaskRunning.collectAsState()
            val recoveryStatus by controller.recoveryStatus.collectAsState()
            val neuralCoreState by controller.neuralCoreState.collectAsState()
            val activityEvents by controller.activityStore.eventsFlow.collectAsState()
            val audioLevel by controller.audioLevel.collectAsState()
            val hasApiKey by controller.prefs.hasApiKeyFlow.collectAsState()
            val useFirebaseLiveVoice by controller.prefs.useFirebaseLiveVoiceFlow.collectAsState()
            val maskedKey by controller.prefs.maskedApiKeyFlow.collectAsState()
            val selectedVoice by controller.prefs.voiceFlow.collectAsState()
            val selectedPersona by controller.prefs.personaFlow.collectAsState()
            val confirmRoutineActions by controller.prefs.confirmRoutineActionsFlow.collectAsState()
            val wakeWordEnabled by controller.prefs.wakeWordEnabledFlow.collectAsState()
            val selectedLanguage by controller.prefs.languageFlow.collectAsState()
            val userName by controller.prefs.userNameFlow.collectAsState()
            val assistantAlias by controller.prefs.assistantDisplayAliasFlow.collectAsState()
            val profileGreeting by controller.prefs.profileGreetingFlow.collectAsState()
            val userSkillsContext by controller.prefs.userSkillsContextFlow.collectAsState()
            val hasPin by controller.prefs.hasPinFlow.collectAsState()
            val appLockEnabled by controller.prefs.appLockEnabledFlow.collectAsState()
            val biometricLockEnabled by controller.prefs.biometricLockEnabledFlow.collectAsState()
            val vaultLockEnabled by controller.prefs.vaultLockEnabledFlow.collectAsState()
            val mirahSectionLocked by controller.prefs.mirahSectionLockedFlow.collectAsState()
            val lockTimeoutSeconds by controller.prefs.lockTimeoutSecondsFlow.collectAsState()
            val handsFreeSendEnabled by controller.prefs.handsFreeSendFlow.collectAsState()
            val sfxMuted by controller.prefs.sfxMutedFlow.collectAsState()
            val buttonSoundsEnabled by controller.prefs.buttonSoundsEnabledFlow.collectAsState()
            val notificationSoundsEnabled by controller.prefs.notificationSoundsEnabledFlow.collectAsState()
            val voiceSoundsEnabled by controller.prefs.voiceSoundsEnabledFlow.collectAsState()
            val startupVolume by controller.prefs.startupVolumeFlow.collectAsState()
            val buttonVolume by controller.prefs.buttonVolumeFlow.collectAsState()
            val notificationVolume by controller.prefs.notificationVolumeFlow.collectAsState()
            val voiceVolume by controller.prefs.voiceVolumeFlow.collectAsState()
            val dashboardLayout by controller.prefs.dashboardLayoutFlow.collectAsState()
            var pendingProtectedRoute by remember { mutableStateOf<Route?>(null) }
            val bioUsable = remember(this@MainActivity) {
                BiometricHelper.checkCapability(this@MainActivity).isUsable
            }
            val isAppLocked = appLockEnabled && !appUnlocked && (hasPin || (biometricLockEnabled && bioUsable))
            var route by remember { mutableStateOf(Route.HOME) }
            val openBrowserSignal by controller.openBrowserSignal.collectAsState()
            androidx.compose.runtime.LaunchedEffect(openBrowserSignal) {
                if (openBrowserSignal > 0L) {
                    route = Route.BROWSER
                }
            }
            val openRecentActivitySignal by controller.openRecentActivitySignal.collectAsState()
            androidx.compose.runtime.LaunchedEffect(openRecentActivitySignal) {
                if (openRecentActivitySignal > 0L) {
                    route = Route.RECENT_ACTIVITY
                }
            }
            val openRouteWithLock: (Route) -> Unit = { target ->
                val needsVaultAuth = (target == Route.API_VAULT && vaultLockEnabled && !vaultUnlocked) ||
                    (target == Route.CHAT && mirahSectionLocked && !mirahSectionUnlocked)
                if (needsVaultAuth && (hasPin || (biometricLockEnabled && bioUsable))) {
                    pendingProtectedRoute = target
                } else {
                    route = target
                }
            }
            androidx.compose.runtime.LaunchedEffect(pendingLaunchAction) {
                val action = pendingLaunchAction ?: return@LaunchedEffect
                pendingLaunchAction = null
                when (action) {
                    JarvisWidgetProvider.LAUNCH_CHAT -> openRouteWithLock(Route.CHAT)
                    JarvisWidgetProvider.LAUNCH_VOICE -> {
                        route = Route.HOME
                        if (!isAppLocked) {
                            controller.toggleManualSession()
                        }
                    }
                }
            }
            val memoryStore = remember { MirahMemoryStore(applicationContext) }
            val historyStore = remember { ChatHistoryStore(applicationContext) }
            val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
            val memoryNotes by memoryStore.notesFlow.collectAsState()
            val sfxEnabled by controller.prefs.sfxEnabledFlow.collectAsState()
            val sfxVolume by controller.prefs.sfxVolumeFlow.collectAsState()
            val bootSequenceEnabled by controller.prefs.bootSequenceEnabledFlow.collectAsState()
            val bootSoundEnabled by controller.prefs.bootSoundEnabledFlow.collectAsState()
            val reducedMotion by controller.prefs.reducedMotionFlow.collectAsState()
            val cursorAnimationsEnabled by controller.prefs.cursorAnimationsEnabledFlow.collectAsState()
            val cursorSoundEnabled by controller.prefs.cursorSoundEnabledFlow.collectAsState()
            val floatingCursorEnabled by controller.prefs.floatingCursorEnabledFlow.collectAsState()
            val currentCursorEvent by controller.cursorController.currentEventFlow.collectAsState()
            val voiceSubtitleState by controller.voiceSubtitleState.collectAsState()
            val cursorControlState by controller.cursorControlState.collectAsState()
            val voiceDeliveryModeName by controller.prefs.voiceDeliveryModeFlow.collectAsState()
            val voiceDeliveryMode = remember(voiceDeliveryModeName) {
                runCatching { org.nayagram.mirahai.voice.VoiceSessionManager.DeliveryMode.valueOf(voiceDeliveryModeName) }
                    .getOrDefault(org.nayagram.mirahai.voice.VoiceSessionManager.DeliveryMode.CONVERSATION)
            }
            val manualCursorMode by controller.prefs.manualCursorModeFlow.collectAsState()
            val airMouseGesturesEnabled by controller.prefs.airMouseGesturesEnabledFlow.collectAsState()
            val airMouseThemeId by controller.prefs.airMouseSparkleThemeFlow.collectAsState()
            val airMouseSizeId by controller.prefs.airMouseCursorSizeFlow.collectAsState()
            val airMouseSparkleEnabled by controller.prefs.airMouseSparkleEffectsFlow.collectAsState()
            val airMouseSmoothingId by controller.prefs.airMouseSmoothingFlow.collectAsState()
            val airMouseSensitivityId by controller.prefs.airMouseSensitivityFlow.collectAsState()
            val airMouseSensitivity = remember(airMouseSensitivityId) {
                org.nayagram.mirahai.cursor.AirMousePolicy.Sensitivity.fromId(airMouseSensitivityId)
            }
            val airMouseTheme = remember(airMouseThemeId) {
                org.nayagram.mirahai.cursor.AirMousePolicy.SparkleTheme.fromId(airMouseThemeId)
            }
            val airMouseSize = remember(airMouseSizeId) {
                org.nayagram.mirahai.cursor.AirMousePolicy.CursorSize.fromId(airMouseSizeId)
            }
            val airMouseSmoothing = remember(airMouseSmoothingId) {
                runCatching {
                    org.nayagram.mirahai.handtracking.HandTrackingPolicy.PointerSmoothingPreset.valueOf(airMouseSmoothingId)
                }.getOrDefault(org.nayagram.mirahai.handtracking.HandTrackingPolicy.PointerSmoothingPreset.BALANCED)
            }
            androidx.compose.runtime.LaunchedEffect(
                airMouseTheme,
                airMouseSize,
                airMouseSparkleEnabled,
                airMouseSensitivity,
                airMouseGesturesEnabled,
                cursorSoundEnabled
            ) {
                org.nayagram.mirahai.service.JarvisAccessibilityService.instance
                    ?.applyAirMouseStyle(airMouseTheme, airMouseSize, airMouseSparkleEnabled)
                org.nayagram.mirahai.service.JarvisAccessibilityService.instance
                    ?.syncAirMousePreferences()
            }
            val cameraUseFrontDefault by controller.prefs.cameraUseFrontDefaultFlow.collectAsState()
            val transientError by controller.transientError.collectAsState()
            val pendingActionApproval by controller.pendingActionApproval.collectAsState()

            var showSplash by remember { mutableStateOf(controller.prefs.isBootSequenceEnabled()) }

            BackHandler(enabled = route != Route.HOME) {
                route = when (route) {
                    Route.API_VAULT, Route.SECURITY_CENTER, Route.DASHBOARD_CUSTOMIZE -> Route.PROFILE
                    Route.API_KEY, Route.VOICE_PICKER, Route.ASSISTANT_PICKER, Route.MEMORY_PRIVACY, Route.ACCESSIBILITY_EXPLAINER, Route.CAPABILITY_DASHBOARD, Route.INTEGRATION_MANAGER, Route.RECENT_ACTIVITY, Route.AIR_MOUSE_SETTINGS -> Route.SETTINGS
                    Route.CHAT, Route.PROFILE, Route.SETTINGS, Route.THEME_PICKER, Route.NEURAL_BRAIN, Route.CAMERA_VISION, Route.BROWSER -> Route.HOME
                    Route.HOME -> Route.HOME
                }
            }

            val protectSensitiveScreen = isAppLocked ||
                pendingProtectedRoute != null ||
                route == Route.API_VAULT ||
                route == Route.API_KEY ||
                route == Route.SECURITY_CENTER
            androidx.compose.runtime.DisposableEffect(protectSensitiveScreen) {
                if (protectSensitiveScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            JarvisTheme(isDark = isDark, forceDarkSystemBars = false) {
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

                            Route.PROFILE -> ProfileOverviewScreen(
                                selectedPersona = selectedPersona,
                                sceneTheme = sceneTheme,
                                userName = userName,
                                assistantAlias = assistantAlias,
                                profileGreeting = profileGreeting,
                                userSkillsContext = userSkillsContext,
                                useFirebaseLiveVoice = useFirebaseLiveVoice,
                                hasApiKey = hasApiKey,
                                maskedApiKey = maskedKey,
                                appLockEnabled = appLockEnabled,
                                vaultLockEnabled = vaultLockEnabled,
                                handsFreeSendEnabled = handsFreeSendEnabled,
                                onSaveProfile = { newUserName, alias, greeting, skills ->
                                    controller.prefs.setUserName(newUserName)
                                    controller.prefs.setAssistantDisplayAlias(alias)
                                    controller.prefs.setProfileGreeting(greeting)
                                    controller.prefs.setUserSkillsContext(skills)
                                    controller.activityStore.record(
                                        org.nayagram.mirahai.data.ActivityCategory.PROFILE,
                                        org.nayagram.mirahai.data.ActivityStatus.COMPLETED,
                                        "Profile updated",
                                        "Personal preferences saved locally"
                                    )
                                },
                                onDeleteProfileData = {
                                    controller.prefs.clearProfileData()
                                    controller.activityStore.record(
                                        org.nayagram.mirahai.data.ActivityCategory.PROFILE,
                                        org.nayagram.mirahai.data.ActivityStatus.INFO,
                                        "Profile data deleted",
                                        "Optional personal profile fields cleared"
                                    )
                                },
                                onOpenApiVault = { openRouteWithLock(Route.API_VAULT) },
                                onOpenSecurityCenter = { route = Route.SECURITY_CENTER },
                                onOpenDashboardCustomize = { route = Route.DASHBOARD_CUSTOMIZE },
                                onOpenPersonaPicker = { route = Route.ASSISTANT_PICKER },
                                onOpenThemePicker = { route = Route.THEME_PICKER },
                                onOpenNeuralBrain = { route = Route.NEURAL_BRAIN },
                                onOpenSettings = { route = Route.SETTINGS },
                                onBack = { route = Route.HOME }
                            )
                            Route.API_VAULT -> ApiVaultScreen(
                                prefs = controller.prefs,
                                hasApiKey = hasApiKey,
                                maskedApiKey = maskedKey,
                                useFirebaseLiveVoice = useFirebaseLiveVoice,
                                vaultLockEnabled = vaultLockEnabled,
                                onBack = { route = Route.PROFILE },
                                onOpenSecurityCenter = { route = Route.SECURITY_CENTER }
                            )
                            Route.SECURITY_CENTER -> SecurityCenterScreen(
                                prefs = controller.prefs,
                                hasPin = hasPin,
                                appLockEnabled = appLockEnabled,
                                biometricLockEnabled = biometricLockEnabled,
                                vaultLockEnabled = vaultLockEnabled,
                                mirahSectionLocked = mirahSectionLocked,
                                lockTimeoutSeconds = lockTimeoutSeconds,
                                handsFreeSendEnabled = handsFreeSendEnabled,
                                confirmRoutineActions = confirmRoutineActions,
                                onBack = { route = Route.PROFILE }
                            )
                            Route.DASHBOARD_CUSTOMIZE -> DashboardCustomizeScreen(
                                layout = dashboardLayout,
                                onSaveLayout = { controller.prefs.setDashboardLayout(it) },
                                onBack = { route = Route.PROFILE }
                            )
                            Route.HOME -> HomeScreen(
                                orbState = orbState,
                                audioLevel = audioLevel,
                                hasApiKey = hasApiKey || useFirebaseLiveVoice,
                                transientError = transientError,
                                onOrbTap = { controller.toggleManualSession() },
                                onOpenSettings = { route = Route.SETTINGS },
                                onOpenChat = { openRouteWithLock(Route.CHAT) },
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
                                onOpenNeuralBrain = { route = Route.NEURAL_BRAIN },
                                onOpenProfile = { route = Route.PROFILE },
                                onOpenCamera = { route = Route.CAMERA_VISION },
                                onOpenBrowser = { route = Route.BROWSER },
                                selectedPersona = selectedPersona,
                                reducedMotion = reducedMotion,
                                userName = userName,
                                assistantAlias = assistantAlias,
                                profileGreeting = profileGreeting,
                                waitingForConfirmation = pendingActionApproval != null,
                                subtitleState = voiceSubtitleState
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
                                cursorAnimationsEnabled = cursorAnimationsEnabled,
                                cursorSoundEnabled = cursorSoundEnabled,
                                floatingCursorEnabled = floatingCursorEnabled,
                                onToggleCursorAnimations = {
                                    controller.prefs.setCursorAnimationsEnabled(it)
                                    if (!it) controller.dismissCursor()
                                },
                                onToggleCursorSound = { controller.prefs.setCursorSoundEnabled(it) },
                                onToggleFloatingCursor = {
                                    controller.prefs.setFloatingCursorEnabled(it)
                                    val svc = org.nayagram.mirahai.service.JarvisAccessibilityService.instance
                                    if (it) {
                                        svc?.startFloatingAirMouse(expandTrackpad = true)
                                    } else {
                                        svc?.stopFloatingAirMouse()
                                        svc?.hideCursor()
                                    }
                                },
                                sfxMuted = sfxMuted,
                                buttonSoundsEnabled = buttonSoundsEnabled,
                                notificationSoundsEnabled = notificationSoundsEnabled,
                                voiceSoundsEnabled = voiceSoundsEnabled,
                                onToggleSfxMuted = { controller.prefs.setSfxMuted(it) },
                                onToggleButtonSounds = { controller.prefs.setButtonSoundsEnabled(it) },
                                onToggleNotificationSounds = { controller.prefs.setNotificationSoundsEnabled(it) },
                                onToggleVoiceSounds = { controller.prefs.setVoiceSoundsEnabled(it) },
                                onOpenProfile = { route = Route.PROFILE },
                                onOpenSecurityCenter = { route = Route.SECURITY_CENTER },
                                onOpenDashboardCustomize = { route = Route.DASHBOARD_CUSTOMIZE },
                                startupVolume = startupVolume,
                                buttonVolume = buttonVolume,
                                notificationVolume = notificationVolume,
                                voiceVolume = voiceVolume,
                                onChangeCategoryVolume = { cat, vol -> controller.prefs.setCategoryVolume(cat, vol) },
                                onPreviewSound = { cue -> controller.soundEngine.play(cue, ignoreLiveVoiceGuard = true, preview = true) },
                                themeMode = themeMode,
                                onSelectThemeMode = { mode -> controller.prefs.setThemeMode(mode) },
                                voiceDeliveryMode = voiceDeliveryMode,
                                onSelectVoiceDeliveryMode = { controller.setVoiceDeliveryMode(it) },
                                manualCursorMode = manualCursorMode,
                                onToggleManualCursorMode = { controller.setManualCursorMode(it) },
                                cameraUseFrontDefault = cameraUseFrontDefault,
                                onToggleCameraUseFrontDefault = { controller.prefs.setCameraUseFrontDefault(it) },
                                onOpenCameraVision = { route = Route.CAMERA_VISION },
                                onOpenBrowser = { route = Route.BROWSER },
                                onOpenAirMouse = { route = Route.AIR_MOUSE_SETTINGS },
                                airMouseThemeLabel = airMouseTheme.displayName,
                                voiceSubtitleState = voiceSubtitleState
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
                                onBack = { route = Route.HOME },
                                liveVoiceState = liveVoiceState,
                                selectedPersona = selectedPersona,
                                phoneTaskRunning = phoneTaskRunning,
                                userSkillsConfigured = userSkillsContext.isNotBlank(),
                                recentToolActivityProvider = { controller.getRecentToolActivity() },
                                reducedMotion = reducedMotion,
                                neuralCoreState = neuralCoreState,
                                audioLevel = audioLevel,
                                recoveryStatus = recoveryStatus,
                                activityEvents = activityEvents,
                                onClearActivityHistory = { controller.clearActivityHistory() }
                            )

                            Route.THEME_PICKER -> ThemePickerScreen(
                                selectedTheme = sceneTheme,
                                isDarkTheme = isDark,
                                onSelectTheme = { picked -> controller.prefs.setSceneTheme(picked) },
                                onToggleDarkMode = { dark -> controller.prefs.setDarkTheme(dark) },
                                onBack = { route = Route.HOME },
                                themeMode = themeMode,
                                onSelectThemeMode = { mode -> controller.prefs.setThemeMode(mode) }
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
                            Route.CAMERA_VISION -> org.nayagram.mirahai.ui.camera.CameraVisionScreen(
                                prefs = controller.prefs,
                                selectedPersona = selectedPersona,
                                hasApiKey = hasApiKey,
                                onOpenApiKey = { route = Route.API_KEY },
                                onBack = { route = Route.HOME },
                                onActivityEvent = controller::recordCameraActivity,
                                onCameraObservation = controller::recordCameraObservation,
                                onRegisterVoiceBridge = controller::registerCameraVisionBridge,
                                onUnregisterVoiceBridge = controller::unregisterCameraVisionBridge,
                                onPlayClickSound = {
                                    controller.soundEngine.play(
                                        org.nayagram.mirahai.audio.RoboticSoundCue.AIR_MOUSE_CLICK,
                                        ignoreLiveVoiceGuard = true
                                    )
                                }
                            )
                            Route.AIR_MOUSE_SETTINGS -> org.nayagram.mirahai.ui.settings.AirMouseSettingsScreen(
                                floatingCursorEnabled = floatingCursorEnabled,
                                systemGesturesEnabled = airMouseGesturesEnabled,
                                clickSoundEnabled = cursorSoundEnabled,
                                sparkleEffectsEnabled = airMouseSparkleEnabled,
                                sparkleTheme = airMouseTheme,
                                cursorSize = airMouseSize,
                                smoothingPreset = airMouseSmoothing,
                                sensitivity = airMouseSensitivity,
                                onSelectSensitivity = { controller.prefs.setAirMouseSensitivity(it.id) },
                                onToggleFloatingCursor = { controller.prefs.setFloatingCursorEnabled(it) },
                                onToggleSystemGestures = { controller.prefs.setAirMouseGesturesEnabled(it) },
                                onToggleClickSound = { controller.prefs.setCursorSoundEnabled(it) },
                                onToggleSparkleEffects = { controller.prefs.setAirMouseSparkleEffectsEnabled(it) },
                                onSelectSparkleTheme = { controller.prefs.setAirMouseSparkleTheme(it.id) },
                                onSelectCursorSize = { controller.prefs.setAirMouseCursorSize(it.id) },
                                onSelectSmoothing = { controller.prefs.setAirMouseSmoothingPreset(it.name) },
                                onPreviewClickSound = { cue ->
                                    controller.soundEngine.play(cue, ignoreLiveVoiceGuard = true, preview = true)
                                },
                                onOpenCameraHandMouse = { route = Route.CAMERA_VISION },
                                onBack = { route = Route.SETTINGS }
                            )
                            Route.BROWSER -> org.nayagram.mirahai.ui.browser.AiBrowserScreen(
                                engine = controller.browserEngine,
                                storage = controller.browserStorage,
                                prefs = controller.prefs,
                                selectedPersona = selectedPersona,
                                hasApiKey = hasApiKey,
                                onOpenApiKey = { route = Route.API_KEY },
                                onBack = { route = Route.HOME },
                                onActivityEvent = controller::recordBrowserActivity
                            )
                        }
                    }

                    AiActionCursorOverlay(
                        event = currentCursorEvent,
                        enabled = cursorAnimationsEnabled,
                        reducedMotion = reducedMotion,
                        onAutoDismiss = controller::dismissCursor,
                        controlState = cursorControlState,
                        sparkleTheme = airMouseTheme,
                        cursorSize = airMouseSize,
                        sparkleEffectsEnabled = airMouseSparkleEnabled,
                        suppressManualPointer = route == Route.SETTINGS ||
                            route == Route.AIR_MOUSE_SETTINGS ||
                            route == Route.ACCESSIBILITY_EXPLAINER ||
                            route == Route.API_KEY ||
                            route == Route.SECURITY_CENTER ||
                            route == Route.CAMERA_VISION ||
                            route == Route.HOME ||
                            route == Route.CHAT,
                        avoidBottomControls = route == Route.CAMERA_VISION ||
                            route == Route.HOME ||
                            route == Route.CHAT ||
                            route == Route.BROWSER,
                        routeKey = route.name,
                        onUserTakeover = controller::onUserCursorTakeover,
                        onResumeAi = controller::resumeAiCursor,
                        onStopAutomation = {
                            controller.setManualCursorMode(false)
                            controller.stopAll()
                        }
                    )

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

                    val targetLocked = pendingProtectedRoute
                    if (targetLocked != null) {
                        AppLockOverlay(
                            title = if (targetLocked == Route.API_VAULT) "API Vault Locked" else "Mirah AI Section Locked",
                            subtitle = "Authenticate with PIN or Biometrics",
                            hasPin = hasPin,
                            biometricAvailable = biometricLockEnabled && bioUsable,
                            onVerifyPin = { controller.prefs.verifyPin(it) },
                            onRequestBiometric = {
                                BiometricHelper.authenticate(
                                    activity = this@MainActivity,
                                    title = "Unlock Protected Section",
                                    subtitle = "Verify identity to continue",
                                    onSuccess = {
                                        if (targetLocked == Route.API_VAULT) vaultUnlocked = true
                                        if (targetLocked == Route.CHAT) mirahSectionUnlocked = true
                                        route = targetLocked
                                        pendingProtectedRoute = null
                                    },
                                    onError = {}
                                )
                            },
                            onUnlocked = {
                                if (targetLocked == Route.API_VAULT) vaultUnlocked = true
                                if (targetLocked == Route.CHAT) mirahSectionUnlocked = true
                                route = targetLocked
                                pendingProtectedRoute = null
                            },
                            onCancel = { pendingProtectedRoute = null }
                        )
                    } else if (isAppLocked) {
                        AppLockOverlay(
                            title = "Mirah AI Locked",
                            subtitle = "Unlock to access your assistant",
                            hasPin = hasPin,
                            biometricAvailable = biometricLockEnabled && bioUsable,
                            onVerifyPin = { controller.prefs.verifyPin(it) },
                            onRequestBiometric = {
                                BiometricHelper.authenticate(
                                    activity = this@MainActivity,
                                    title = "Unlock Mirah AI",
                                    subtitle = "Verify identity to continue",
                                    onSuccess = { appUnlocked = true },
                                    onError = {}
                                )
                            },
                            onUnlocked = { appUnlocked = true }
                        )
                    }

                    MirahSplashOverlay(
                        visible = showSplash,
                        reducedMotion = reducedMotion,
                        connectionStatus = when {
                            useFirebaseLiveVoice -> "Firebase Live Ready"
                            hasApiKey -> "Gemini API Ready"
                            else -> "Setup AI Provider in Profile"
                        },
                        onPlayCue = { cue -> controller.soundEngine.play(cue, ignoreLiveVoiceGuard = true) },
                        onFinished = { showSplash = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLaunchAction = intent.getStringExtra(JarvisWidgetProvider.EXTRA_LAUNCH_ACTION)
    }

    override fun onStop() {
        super.onStop()
        controller.setAppInForeground(false)
        lastBackgroundAtMs = System.currentTimeMillis()
        // Stop non-essential UI SFX when leaving foreground without claiming wake-word service stopped.
        controller.soundEngine.stopActiveTrack()
    }

    override fun onDestroy() {
        controller.stopNetworkMonitoring()
        if (isFinishing) {
            controller.soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.SHUTDOWN, ignoreLiveVoiceGuard = true)
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        controller.setAppInForeground(true)
        controller.syncWakeWordServiceState()
        if (lastBackgroundAtMs > 0L) {
            val elapsedSec = (System.currentTimeMillis() - lastBackgroundAtMs) / 1000L
            if (elapsedSec >= controller.prefs.getLockTimeoutSeconds()) {
                if (controller.prefs.isAppLockEnabled()) appUnlocked = false
                if (controller.prefs.isVaultLockEnabled()) vaultUnlocked = false
                if (controller.prefs.isMirahSectionLocked()) mirahSectionUnlocked = false
            }
        }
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
