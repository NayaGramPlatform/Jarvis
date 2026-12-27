package org.nayagram.mirahai.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.agent.AgentToolCall
import org.nayagram.mirahai.agent.OneShotApprovalGate
import org.nayagram.mirahai.live.LiveVoiceSession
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
import java.util.concurrent.Executors

/**
 * Serializes all microphone transitions so only WakeWordEngine OR LiveVoiceSession owns the mic.
 */
class JarvisController private constructor(context: Context) {

    private val appContext = context.applicationContext
    val prefs = JarvisPreferences(appContext)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // The approval gate is owned by the controller so only trusted app UI
    // callbacks can approve or cancel pending model-requested actions.
    private val actionApprovalGate = OneShotApprovalGate()
    private val _pendingActionApproval =
        MutableStateFlow<OneShotApprovalGate.PendingApproval?>(null)
    val pendingActionApproval: StateFlow<OneShotApprovalGate.PendingApproval?> =
        _pendingActionApproval.asStateFlow()
    private var approvalExpiryJob: Job? = null
    private val micExecutor = Executors.newSingleThreadExecutor()

    private val wakeWordEngine = WakeWordEngine(appContext)
    private val toolDispatcher = ToolDispatcher(
        context = appContext,
        prefs = prefs,
        onVoiceSwitched = {
            activeSession?.requestVoiceReconnect()
        }
    )

    private val _orbState = MutableStateFlow(OrbState.STANDBY)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _transientError = MutableStateFlow<String?>(null)
    val transientError: StateFlow<String?> = _transientError.asStateFlow()

    private val _phoneTaskRunning = MutableStateFlow(false)
    val phoneTaskRunning: StateFlow<Boolean> = _phoneTaskRunning.asStateFlow()

    @Volatile
    private var activeSession: LiveVoiceSession? = null
    private var errorClearJob: Job? = null

    fun syncWakeWordServiceState() {
        val shouldRun = prefs.isWakeWordEnabled() && hasRecordAudioPermission()
        if (shouldRun) {
            val intent = Intent(appContext, JarvisForegroundService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
            ensureWakeListeningIfStandby()
        } else {
            stopWakeWordOnly()
            if (activeSession == null) {
                appContext.stopService(Intent(appContext, JarvisForegroundService::class.java))
            }
        }
    }

    fun ensureWakeListeningIfStandby() {
        micExecutor.execute {
            if (activeSession != null) return@execute
            if (!prefs.isWakeWordEnabled() || !hasRecordAudioPermission()) {
                wakeWordEngine.stopSync()
                return@execute
            }
            if (!wakeWordEngine.isRunning()) {
                wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err -> showTransientError(err) }
                )
            }
        }
    }

    fun stopWakeWordOnly() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
        }
    }

    fun toggleManualSession() {
        micExecutor.execute {
            val running = activeSession
            if (running != null) {
                running.stop()
                return@execute
            }
            if (!hasRecordAudioPermission()) {
                showTransientError("mic permission needed")
                return@execute
            }
            if (prefs.getApiKey().isNullOrBlank()) {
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
        displayDescription: String
    ): OneShotApprovalGate.PendingApproval {
        val pending = actionApprovalGate.stage(call, displayDescription)
        approvalExpiryJob?.cancel()
        _pendingActionApproval.value = pending
        // Keep the visible dialog in sync with the gate's 30-second default TTL.
        // Expiry clears UI state; the gate independently rejects expired approval.
        approvalExpiryJob = scope.launch {
            val remaining = (pending.expiresAtMillis - (System.nanoTime() / 1_000_000L))
                .coerceAtLeast(0L)
            delay(remaining)
            if (_pendingActionApproval.value?.approvalId == pending.approvalId) {
                actionApprovalGate.cancel(pending.approvalId)
                _pendingActionApproval.value = null
            }
        }
        return pending
    }

    /** Called only from the trusted in-app Approve button. */
    fun approveAction(approvalId: String) {
        if (actionApprovalGate.approveFromTrustedUi(approvalId)) {
            approvalExpiryJob?.cancel()
            approvalExpiryJob = null
            _pendingActionApproval.value = null
        }
    }

    /** Called from the trusted in-app Cancel/dismiss controls. */
    fun cancelActionApproval(approvalId: String) {
        actionApprovalGate.cancel(approvalId)
        if (_pendingActionApproval.value?.approvalId == approvalId) {
            approvalExpiryJob?.cancel()
            approvalExpiryJob = null
            _pendingActionApproval.value = null
        }
    }

    /** Consume an approval against the exact original tool call, once only. */
    fun consumeActionApproval(
        approvalId: String,
        call: AgentToolCall
    ): OneShotApprovalGate.ApprovedAction? =
        actionApprovalGate.consume(approvalId, call)

    private fun clearActionApproval() {
        approvalExpiryJob?.cancel()
        approvalExpiryJob = null
        _pendingActionApproval.value?.let { actionApprovalGate.cancel(it.approvalId) }
        _pendingActionApproval.value = null
        actionApprovalGate.clear()
    }

    fun cancelActiveTask() {
        clearActionApproval()
        toolDispatcher.cancel()
        _phoneTaskRunning.value = false
        JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
    }

    fun stopAll() {
        clearActionApproval()
        toolDispatcher.cancel()
        micExecutor.execute {
            activeSession?.stop()
            activeSession = null
            wakeWordEngine.stopSync()
            _orbState.value = OrbState.STANDBY
            _audioLevel.value = 0f
            _phoneTaskRunning.value = false
        }
    }

    private fun onWakePhraseDetected() {
        micExecutor.execute {
            wakeWordEngine.stopSync()
            if (prefs.getApiKey().isNullOrBlank()) {
                showTransientError("add your api key in settings")
                if (prefs.isWakeWordEnabled() && hasRecordAudioPermission()) {
                    wakeWordEngine.start(
                        onWakeDetected = { onWakePhraseDetected() },
                        onError = { err -> showTransientError(err) }
                    )
                }
                return@execute
            }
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
                if (prefs.isWakeWordEnabled()) {
                    JarvisForegroundService.updateNotificationState(appContext, taskRunning = running)
                }
            },
            onError = { err -> showTransientError(err) },
            onSessionFinished = { handleSessionFinished() }
        )
        activeSession = session
        session.start()
    }

    private fun handleSessionFinished() {
        micExecutor.execute {
            activeSession = null
            _orbState.value = OrbState.STANDBY
            _audioLevel.value = 0f
            _phoneTaskRunning.value = false
            if (prefs.isWakeWordEnabled() && hasRecordAudioPermission()) {
                JarvisForegroundService.updateNotificationState(appContext, taskRunning = false)
                wakeWordEngine.start(
                    onWakeDetected = { onWakePhraseDetected() },
                    onError = { err -> showTransientError(err) }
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
