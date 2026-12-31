package org.nayagram.mirahai.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import org.nayagram.mirahai.data.ActivityCategory
import org.nayagram.mirahai.cursor.ActionCursorController
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.data.ActivityStatus
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.data.NeuralCoreState
import org.nayagram.mirahai.data.SystemActivityStore
import org.nayagram.mirahai.agent.AgentToolCall
import org.nayagram.mirahai.agent.OneShotApprovalGate
import org.nayagram.mirahai.live.LiveConversationMemory
import org.nayagram.mirahai.live.LiveVoiceSession
import org.nayagram.mirahai.live.LiveVoiceState
import org.nayagram.mirahai.tools.ToolApprovalFormatter
import org.nayagram.mirahai.tools.ToolDispatcher
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.wake.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serializes all microphone transitions so only WakeWordEngine OR LiveVoiceSession owns the mic.
 */
class JarvisController private constructor(context: Context) {

    private val appContext = context.applicationContext
    val prefs = JarvisPreferences(appContext)
    val soundEngine = org.nayagram.mirahai.audio.RoboticSoundEngine(appContext, prefs)
    val activityStore = SystemActivityStore()
    val cursorController = ActionCursorController()
    val conversationMemory = LiveConversationMemory()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // The approval gate is owned by the controller so only trusted app UI
    // callbacks can approve or cancel pending model-requested actions.
    private val actionApprovalGate = OneShotApprovalGate()
    val cursorControlEngine = org.nayagram.mirahai.cursor.CursorControlEngine().also { eng ->
        eng.setManualMode(prefs.isManualCursorModeEnabled())
    }
    val cursorControlState: StateFlow<org.nayagram.mirahai.cursor.CursorControlEngine.CursorControlState> =
        cursorControlEngine.stateFlow
    val unifiedAgentEngine = org.nayagram.mirahai.agent.UnifiedAgentEngine()
    val browserStorage = org.nayagram.mirahai.browser.BrowserStorage(appContext)
    val browserEngine: org.nayagram.mirahai.browser.AiBrowserEngine = org.nayagram.mirahai.browser.AiBrowserEngine(
        onStateObserver = { event, detail, tabId ->
            when (event) {
                "navigate" -> activityStore.record(ActivityCategory.BROWSER, ActivityStatus.STARTED, "Opening website", detail)
                "loaded" -> activityStore.record(ActivityCategory.BROWSER, ActivityStatus.COMPLETED, "Loaded webpage", detail)
                "error" -> activityStore.record(ActivityCategory.BROWSER, ActivityStatus.FAILED, "Browser error", detail)
                "takeover" -> {
                    unifiedAgentEngine.onUserTakeover(detail)
                    activityStore.record(ActivityCategory.BROWSER, ActivityStatus.INFO, "Manual browser control", detail)
                }
            }
            val activeTab = browserEngine.stateFlow.value.tabs.firstOrNull { it.id == tabId }
            if (activeTab != null) {
                unifiedAgentEngine.recordBrowserObservation(
                    tabId = activeTab.id,
                    url = activeTab.url,
                    title = activeTab.title,
                    scopeNote = activeTab.pageContext.scopeNote,
                    isLoaded = activeTab.pageContext.isLoaded
                )
            }
        }
    ).also { engine ->
        engine.hydratePersistence(
            bookmarks = browserStorage.loadBookmarks(),
            history = browserStorage.loadHistory(),
            provider = browserStorage.loadSearchProvider()
        )
    }
    private val _openBrowserSignal = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val openBrowserSignal: StateFlow<Long> = _openBrowserSignal.asStateFlow()
    private val _openRecentActivitySignal = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val openRecentActivitySignal: StateFlow<Long> = _openRecentActivitySignal.asStateFlow()

    private val _pendingActionApproval =
        MutableStateFlow<OneShotApprovalGate.PendingApproval?>(null)
    val pendingActionApproval: StateFlow<OneShotApprovalGate.PendingApproval?> =
        _pendingActionApproval.asStateFlow()
    // Serializes controller-owned approval state across dispatcher and UI threads.
    private val approvalStateLock = Any()
    private var approvalExpiryJob: Job? = null
    private val micExecutor = Executors.newSingleThreadExecutor()

    private val wakeWordEngine = WakeWordEngine(appContext)
    private val approvalWaiters = ApprovalWaiterRegistry()

    private val toolDispatcher = ToolDispatcher(
        context = appContext,
        prefs = prefs,
        onVoiceSwitched = {
            activeSession?.requestVoiceReconnect()
        },
        trustedApprovalVerifier = { toolName, args ->
            requestAndConsumeTrustedApproval(toolName, args)
        },
        onActivityEvent = { cat, st, title, detail ->
            activityStore.record(cat, st, title, detail)
        },
        onOpenRecentActivity = {
            _openRecentActivitySignal.value = System.currentTimeMillis()
        },
        onActionExecuteCue = {
            soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.ACTION_EXECUTE)
        },
        onCursorEvent = { event ->
            emitRealCursorEvent(event)
        },
        onBrowserAction = { action, value ->
            val type = org.nayagram.mirahai.browser.WebActionRegistry.WebActionType.fromWireName(action)
            if (type == null) {
                "Unknown browser action: $action"
            } else {
                val forbidden = org.nayagram.mirahai.browser.WebActionRegistry.checkForbiddenRequest(value)
                if (forbidden != null) {
                    "Blocked: $forbidden"
                } else {
                    _openBrowserSignal.value = System.currentTimeMillis()
                    browserEngine.executeAction(type, value, fromAi = true)
                }
            }
        },
        cursorControlEngine = cursorControlEngine,
        unifiedAgentEngine = unifiedAgentEngine
    )

    private val _orbState = MutableStateFlow(OrbState.STANDBY)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _liveVoiceState = MutableStateFlow(LiveVoiceState.DISCONNECTED)
    val liveVoiceState: StateFlow<LiveVoiceState> = _liveVoiceState.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _transientError = MutableStateFlow<String?>(null)
    val transientError: StateFlow<String?> = _transientError.asStateFlow()

    private val _phoneTaskRunning = MutableStateFlow(false)
    val phoneTaskRunning: StateFlow<Boolean> = _phoneTaskRunning.asStateFlow()

    private val _recoveryStatus = MutableStateFlow<String?>(null)
    val recoveryStatus: StateFlow<String?> = _recoveryStatus.asStateFlow()

    private val _neuralCoreState = MutableStateFlow(NeuralCoreState.IDLE)
    val neuralCoreState: StateFlow<NeuralCoreState> = _neuralCoreState.asStateFlow()

    val voiceSessionManager = org.nayagram.mirahai.voice.VoiceSessionManager().also { mgr ->
        val savedMode = runCatching {
            org.nayagram.mirahai.voice.VoiceSessionManager.DeliveryMode.valueOf(prefs.getVoiceDeliveryMode())
        }.getOrDefault(org.nayagram.mirahai.voice.VoiceSessionManager.DeliveryMode.CONVERSATION)
        mgr.setDeliveryMode(savedMode)
    }
    val voiceSubtitleState: StateFlow<org.nayagram.mirahai.voice.VoiceSessionManager.VoiceSubtitleState> =
        voiceSessionManager.stateFlow


    private fun refreshNeuralCoreState() {
        _neuralCoreState.value = NeuralCoreState.resolve(
            liveVoiceState = _liveVoiceState.value,
            phoneTaskRunning = _phoneTaskRunning.value,
            isRecovering = !_recoveryStatus.value.isNullOrBlank()
        )
    }

    @Volatile
    private var activeSession: LiveVoiceSession? = null
    @Volatile
    private var wakeModelUnavailable = false
    private var errorClearJob: Job? = null

    fun getRecentToolActivity(): List<ToolDispatcher.AuditEntry> = toolDispatcher.getAuditSnapshot().asReversed()
    fun clearActivityHistory() { activityStore.clear() }

    fun syncWakeWordServiceState() {
        val shouldRun = prefs.isWakeWordEnabled() && hasRecordAudioPermission()
        if (shouldRun) {
            wakeModelUnavailable = false
            val intent = Intent(appContext, JarvisForegroundService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
            ensureWakeListeningIfStandby(showError = true)
        } else {
            stopWakeWordOnly()
            if (activeSession == null) {
                appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
            }
        }
    }

    fun ensureWakeListeningIfStandby(showError: Boolean = false) {
        micExecutor.execute {
            if (activeSession != null) return@execute
            if (!prefs.isWakeWordEnabled() || !hasRecordAudioPermission()) {
                wakeWordEngine.stopSync()
                return@execute
            }
            if (!showError && wakeModelUnavailable) return@execute
            if (!wakeWordEngine.isRunning()) {
                val started = wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err ->
                        wakeModelUnavailable = err.contains("model", ignoreCase = true) || err.contains("init", ignoreCase = true)
                        if (showError) showTransientError(err)
                    }
                )
                if (started) wakeModelUnavailable = false
            }
        }
    }

    fun stopWakeWordOnly() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
        }
    }

    /** Applies a character change and asks an active Live session to adopt its prompt and voice. */
    @Volatile
    private var appInForeground: Boolean = true

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground = inForeground
        if (inForeground) {
            unifiedAgentEngine.onAppForegrounded()
            // Prevent duplicate overlapping cursors while Mirah AI itself is visible.
            JarvisAccessibilityService.instance?.hideCursor()
        } else {
            unifiedAgentEngine.onAppBackgrounded()
            cursorController.clear()
        }
    }

    fun recordCameraActivity(title: String, detail: String, isError: Boolean) {
        activityStore.record(
            ActivityCategory.CAMERA,
            if (isError) ActivityStatus.FAILED else ActivityStatus.INFO,
            title,
            detail
        )
    }

    fun recordCameraObservation(question: String, summary: String, lensLabel: String) {
        unifiedAgentEngine.recordCameraObservation(question, summary, lensLabel)
    }

    fun recordBrowserActivity(title: String, detail: String, isError: Boolean) {
        activityStore.record(
            ActivityCategory.BROWSER,
            if (isError) ActivityStatus.FAILED else ActivityStatus.INFO,
            title,
            detail
        )
    }

    fun emitRealCursorEvent(event: ActionCursorEvent) {
        val animOn = prefs.isCursorAnimationsEnabled()
        val reduced = prefs.isReducedMotionEnabled()
        val emitted = cursorController.emit(event, animationsEnabled = animOn, reducedMotion = reduced)
        if (!emitted) return
        if (event.state == CursorState.CLICKING && prefs.isCursorSoundEnabled()) {
            soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.BUTTON_CLICK)
        }
        if (!appInForeground && prefs.isFloatingCursorEnabled() && animOn && !reduced) {
            // Outside Mirah AI: render only the global Accessibility pointer overlay.
            cursorController.clear()
            JarvisAccessibilityService.instance?.showCursorEvent(event)
        } else {
            // Inside Mirah AI: render only the in-app Compose pointer (never double-draw).
            JarvisAccessibilityService.instance?.hideCursor()
        }
    }

    fun dismissCursor() {
        cursorController.clear()
        JarvisAccessibilityService.instance?.hideCursor()
    }

    fun setVoiceDeliveryMode(mode: org.nayagram.mirahai.voice.VoiceSessionManager.DeliveryMode) {
        prefs.setVoiceDeliveryMode(mode.name)
        voiceSessionManager.setDeliveryMode(mode)
        activeSession?.requestVoiceReconnect()
    }

    fun setManualCursorMode(enabled: Boolean) {
        prefs.setManualCursorModeEnabled(enabled)
        cursorControlEngine.setManualMode(enabled)
    }

    fun onUserCursorTakeover(normX: Float, normY: Float) {
        cursorControlEngine.onUserTakeover(normX, normY)
        unifiedAgentEngine.onUserTakeover("User took manual cursor control")
        browserEngine.onUserTakeover("User took control")
        toolDispatcher.cancel()
    }

    fun resumeAiCursor() {
        prefs.setManualCursorModeEnabled(false)
        cursorControlEngine.resumeAi()
        toolDispatcher.clearCancellationForResume()
        unifiedAgentEngine.resumeAfterRefresh("AI resumed — refreshing screen context")
    }

    fun selectAssistantPersona(persona: org.nayagram.mirahai.data.AssistantPersona) {
        prefs.setPersona(persona)
        voiceSessionManager.interrupt()
        unifiedAgentEngine.onPersonaSwitched(persona)
        val profile = org.nayagram.mirahai.agent.SharedCapabilityEngine.resolveFor(persona)
        activityStore.record(
            ActivityCategory.PROFILE,
            ActivityStatus.INFO,
            "${profile.displayName} selected",
            "Equal capability engine active · ${profile.eligibleActionCount} tools ready"
        )
        emitRealCursorEvent(
            ActionCursorEvent(
                targetApp = "Mirah AI",
                targetDescription = "${profile.displayName} ready",
                actionType = "persona_switch",
                state = CursorState.COMPLETED,
                normalizedX = 0.5f,
                normalizedY = 0.24f
            )
        )
        activeSession?.requestVoiceReconnect()
    }

    fun toggleManualSession() {
        micExecutor.execute {
            val running = activeSession
            if (running != null) {
                running.stop()
                return@execute
            }
            if (!hasRecordAudioPermission()) {
                activityStore.record(ActivityCategory.PERMISSION, ActivityStatus.FAILED, "Microphone permission required", "This operation needs your permission.")
                showTransientError("mic permission needed")
                return@execute
            }
            if (!prefs.isLiveVoiceConfigured()) {
                activityStore.record(ActivityCategory.SYSTEM, ActivityStatus.FAILED, "Voice provider not configured", "Add an API key or enable Firebase AI Logic.")
                showTransientError("add your api key in settings")
                return@execute
            }
            wakeWordEngine.stopSync()
            startLiveSessionInternal()
        }
    }

    /**
     * Stage one exact tool call for visible confirmation. This method does not
     * authorize execution; callers must still consume the matching approval.
     */
    fun stageActionApproval(
        call: AgentToolCall,
        displayDescription: String,
        waiter: Pair<AtomicBoolean, CountDownLatch>? = null,
        exactContentPreview: String? = null
    ): OneShotApprovalGate.PendingApproval = synchronized(approvalStateLock) {
        // Stage under the same lock as controller state so concurrent requests
        // cannot publish an older dialog after a newer gate entry has replaced it.
        val pending = actionApprovalGate.stage(call, displayDescription, exactContentPreview)
        // Staging replaces the gate entry even when no blocking caller supplied
        // a waiter. Always release any older waiter so it cannot remain blocked
        // after its approval has become impossible to consume.
        approvalWaiters.replace(pending.approvalId, waiter)
        approvalExpiryJob?.cancel()
        _pendingActionApproval.value = pending
        activityStore.record(ActivityCategory.PERMISSION, ActivityStatus.WAITING_CONFIRMATION, "Confirmation requested", displayDescription)

        // Expiry is serialized with approve/cancel/stage. The coroutine never
        // holds this lock while delaying.
        approvalExpiryJob = scope.launch {
            val remaining = (pending.expiresAtMillis - (System.nanoTime() / 1_000_000L))
                .coerceAtLeast(0L)
            delay(remaining)
            synchronized(approvalStateLock) {
                if (_pendingActionApproval.value?.approvalId == pending.approvalId) {
                    actionApprovalGate.cancel(pending.approvalId)
                    _pendingActionApproval.value = null
                    approvalExpiryJob = null
                }
                approvalWaiters.complete(pending.approvalId, approved = false)
            }
        }
        pending
    }

    /**
     * Stages a consequential tool call for trusted Compose UI approval, blocks
     * the dispatcher thread until the user decides (or TTL expires), and
     * consumes the one-shot approval exactly once against the exact call.
     */
    private fun requestAndConsumeTrustedApproval(
        toolName: String,
        args: Map<String, String>
    ): Boolean {
        // Never block the Android main thread waiting for a dialog on that same thread.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return false
        }
        val call = AgentToolCall(toolName, args)
        val description = ToolApprovalFormatter.describe(toolName, args)
        val exactPreview = ToolApprovalFormatter.exactContentPreview(toolName, args)
        val decision = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val pending = runCatching {
            stageActionApproval(call, description, waiter = decision to latch, exactContentPreview = exactPreview)
        }.getOrElse {
            return false
        }

        return try {
            val completed = latch.await(OneShotApprovalGate.DEFAULT_TTL_MILLIS, TimeUnit.MILLISECONDS)
            if (!completed || !decision.get()) {
                cancelActionApproval(pending.approvalId)
                false
            } else {
                synchronized(approvalStateLock) {
                    actionApprovalGate.consume(pending.approvalId, call) != null
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            cancelActionApproval(pending.approvalId)
            false
        } finally {
            synchronized(approvalStateLock) {
                approvalWaiters.clearIfCurrent(pending.approvalId)
            }
        }
    }

    /** Called only from the trusted in-app Approve button. */
    fun approveAction(approvalId: String) {
        synchronized(approvalStateLock) {
            if (actionApprovalGate.approveFromTrustedUi(approvalId)) {
                approvalExpiryJob?.cancel()
                approvalExpiryJob = null
                if (_pendingActionApproval.value?.approvalId == approvalId) {
                    _pendingActionApproval.value = null
                }
                approvalWaiters.complete(approvalId, approved = true)
                activityStore.record(ActivityCategory.PERMISSION, ActivityStatus.COMPLETED, "Action approved", "User confirmed one-shot request")
            }
        }
    }

    /** Called from the trusted in-app Cancel/dismiss controls. */
    fun cancelActionApproval(approvalId: String) {
        synchronized(approvalStateLock) {
            actionApprovalGate.cancel(approvalId)
            if (_pendingActionApproval.value?.approvalId == approvalId) {
                approvalExpiryJob?.cancel()
                approvalExpiryJob = null
                _pendingActionApproval.value = null
            }
            approvalWaiters.complete(approvalId, approved = false)
            activityStore.record(ActivityCategory.PERMISSION, ActivityStatus.CANCELLED, "Action cancelled", "Request was not approved")
        }
    }

    /** Consume an approval against the exact original tool call, once only. */
    fun consumeActionApproval(
        approvalId: String,
        call: AgentToolCall
    ): OneShotApprovalGate.ApprovedAction? =
        synchronized(approvalStateLock) {
            actionApprovalGate.consume(approvalId, call)
        }

    private fun clearActionApproval() {
        synchronized(approvalStateLock) {
            approvalExpiryJob?.cancel()
            approvalExpiryJob = null
            _pendingActionApproval.value?.let { actionApprovalGate.cancel(it.approvalId) }
            _pendingActionApproval.value = null
            approvalWaiters.clear()
            actionApprovalGate.clear()
        }
    }

    fun cancelActiveTask() {
        clearActionApproval()
        toolDispatcher.cancel()
        cursorControlEngine.stopAll()
        unifiedAgentEngine.cancelActiveTask("Cancelled by user")
        _phoneTaskRunning.value = false
        refreshNeuralCoreState()
        activityStore.record(ActivityCategory.ACTION, ActivityStatus.CANCELLED, "Task stopped", "Cancelled by user")
        JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
    }

    /** Interrupts Mirah's current spoken reply while keeping the live session connected. */
    fun stopSpeaking() {
        voiceSessionManager.interrupt()
        activeSession?.stopSpeaking()
    }

    fun stopAll() {
        clearActionApproval()
        toolDispatcher.cancel()
        cursorControlEngine.stopAll()
        voiceSessionManager.clearToIdle()
        micExecutor.execute {
            activeSession?.stop()
            activeSession = null
            wakeWordEngine.stopSync()
            _orbState.value = OrbState.STANDBY
            _liveVoiceState.value = LiveVoiceState.DISCONNECTED
            _audioLevel.value = 0f
            _phoneTaskRunning.value = false
            _recoveryStatus.value = null
            refreshNeuralCoreState()
        }
    }

    private fun onWakePhraseDetected() {
        micExecutor.execute {
            // A queued wake callback must not reopen the mic after the user disabled wake word.
            wakeWordEngine.stopSync()
            if (!prefs.isWakeWordEnabled() || !hasRecordAudioPermission()) return@execute
            if (!prefs.isLiveVoiceConfigured()) {
                showTransientError("add your api key in settings")
                if (prefs.isWakeWordEnabled() && hasRecordAudioPermission()) {
                    wakeWordEngine.start(
                        onWakeDetected = { onWakePhraseDetected() },
                        onError = { err -> showTransientError(err) }
                    )
                }
                return@execute
            }
            activityStore.record(ActivityCategory.VOICE, ActivityStatus.STARTED, "Wake phrase detected", "Starting live voice session")
            startLiveSessionInternal()
        }
    }

    private fun startLiveSessionInternal() {
        if (activeSession != null) return
        val session = LiveVoiceSession(
            context = appContext,
            prefs = prefs,
            toolDispatcher = toolDispatcher,
            onStateChanged = { state -> _orbState.value = state },
            onAudioLevel = { level -> _audioLevel.value = level },
            onPhoneTaskRunning = { running ->
                _phoneTaskRunning.value = running
                refreshNeuralCoreState()
                if (prefs.isWakeWordEnabled()) {
                    JarvisForegroundService.updateNotificationState(appContext, taskRunning = running)
                }
            },
            onError = { err ->
                voiceSessionManager.setDiagnosticState(
                    org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.FAILED,
                    err
                )
                showTransientError(err)
            },
            onSessionFinished = { handleSessionFinished() },
            onLiveStateChanged = { state ->
                val previous = _liveVoiceState.value
                _liveVoiceState.value = state
                refreshNeuralCoreState()
                org.nayagram.mirahai.widget.JarvisWidgetProvider.updateAll(
                    appContext,
                    when (state) {
                        LiveVoiceState.CONNECTING -> "Connecting..."
                        LiveVoiceState.LISTENING -> "Listening..."
                        LiveVoiceState.THINKING -> "Processing..."
                        LiveVoiceState.SPEAKING -> "Speaking..."
                        LiveVoiceState.ERROR -> "Error · Tap to retry"
                        LiveVoiceState.DISCONNECTED -> "Ready · Tap Voice or Chat"
                    }
                )
                soundEngine.setLiveVoiceBusy(state == LiveVoiceState.LISTENING || state == LiveVoiceState.SPEAKING)
                when (state) {
                    LiveVoiceState.CONNECTING -> voiceSessionManager.setDiagnosticState(
                        org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.RECOVERING,
                        "Connecting voice…"
                    )
                    LiveVoiceState.LISTENING -> voiceSessionManager.setDiagnosticState(
                        org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.LISTENING
                    )
                    LiveVoiceState.THINKING -> voiceSessionManager.setDiagnosticState(
                        org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.PROCESSING
                    )
                    LiveVoiceState.SPEAKING -> {
                        if (voiceSessionManager.stateFlow.value.diagnosticState !=
                            org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.SPEAKING
                        ) {
                            voiceSessionManager.beginOutput(
                                engine = org.nayagram.mirahai.voice.VoiceSessionManager.OutputEngine.GEMINI_LIVE,
                                persona = prefs.getPersona()
                            )
                        }
                    }
                    LiveVoiceState.ERROR -> {
                        if (voiceSessionManager.stateFlow.value.diagnosticState !=
                            org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.FAILED
                        ) {
                            voiceSessionManager.setDiagnosticState(
                                org.nayagram.mirahai.voice.VoiceSessionManager.VoiceDiagnosticState.FAILED
                            )
                        }
                    }
                    LiveVoiceState.DISCONNECTED -> {
                        if (previous.isSessionActive()) voiceSessionManager.clearToIdle()
                    }
                }
                when {
                    state == LiveVoiceState.LISTENING && previous == LiveVoiceState.CONNECTING ->
                        soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.LISTENING, ignoreLiveVoiceGuard = true)
                    state == LiveVoiceState.ERROR && previous != LiveVoiceState.ERROR ->
                        soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.WARNING, ignoreLiveVoiceGuard = true)
                    state == LiveVoiceState.DISCONNECTED && previous.isSessionActive() -> {
                        soundEngine.stopActiveTrack()
                        soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.SHUTDOWN, ignoreLiveVoiceGuard = true)
                    }
                }
            },
            onRecovering = { isRec, msg ->
                val wasRec = !_recoveryStatus.value.isNullOrBlank()
                _recoveryStatus.value = if (isRec) msg else null
                refreshNeuralCoreState()
                if (wasRec && !isRec && _liveVoiceState.value != LiveVoiceState.ERROR && activeSession != null) {
                    soundEngine.play(org.nayagram.mirahai.audio.RoboticSoundCue.RECOVERY_DONE, ignoreLiveVoiceGuard = true)
                }
            },
            onActivityEvent = { cat, st, title, detail ->
                activityStore.record(cat, st, title, detail)
            },
            conversationMemory = conversationMemory,
            onSubtitleChunk = { isUser, text ->
                if (isUser) {
                    voiceSessionManager.onUserSpeechChunk(text)
                } else {
                    voiceSessionManager.onAssistantSpeechChunk(text)
                }
            },
            crossModalContextProvider = {
                buildString {
                    appendLine(unifiedAgentEngine.buildPromptContext())
                    val browserCtx = browserEngine.buildPromptContextSummary()
                    if (browserCtx.isNotBlank()) {
                        appendLine()
                        appendLine(browserCtx)
                    }
                }.trim()
            }
        )
        activeSession = session
        session.start()
    }

    private fun handleSessionFinished() {
        // A session can end while ToolDispatcher is blocked waiting for the
        // trusted approval UI. Release that waiter immediately instead of
        // leaving the dispatcher thread blocked until the approval TTL expires.
        clearActionApproval()
        micExecutor.execute {
            activeSession = null
            _orbState.value = OrbState.STANDBY
            if (_liveVoiceState.value != LiveVoiceState.ERROR) {
                _liveVoiceState.value = LiveVoiceState.DISCONNECTED
                voiceSessionManager.clearToIdle()
            }
            _audioLevel.value = 0f
            _phoneTaskRunning.value = false
            _recoveryStatus.value = null
            refreshNeuralCoreState()
            if (prefs.isWakeWordEnabled() && hasRecordAudioPermission() && !wakeModelUnavailable) {
                JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
                wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err ->
                        wakeModelUnavailable = err.contains("model", ignoreCase = true) || err.contains("init", ignoreCase = true)
                    }
                )
            }
        }
    }

    private fun showTransientError(message: String) {
        scope.launch {
            errorClearJob?.cancel()
            _transientError.value = message.lowercase()
            errorClearJob = launch {
                delay(4_500L)
                _transientError.value = null
                if (activeSession == null && _liveVoiceState.value == LiveVoiceState.ERROR) {
                    _liveVoiceState.value = LiveVoiceState.DISCONNECTED
                    refreshNeuralCoreState()
                }
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        @Volatile
        private var instance: JarvisController? = null

        fun getInstance(context: Context): JarvisController {
            return instance ?: synchronized(this) {
                instance ?: JarvisController(context.applicationContext).also { instance = it }
            }
        }
    }
}
