package org.nayagram.mirahai.live

import android.content.Context
import android.os.SystemClock
import com.google.gson.JsonObject
import org.nayagram.mirahai.audio.AudioSessionRouter
import org.nayagram.mirahai.audio.ChimePlayer
import org.nayagram.mirahai.audio.MicRecorder
import org.nayagram.mirahai.audio.PcmPlayer
import org.nayagram.mirahai.data.ActivityCategory
import org.nayagram.mirahai.data.ActivityStatus
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.tools.ToolDispatcher
import org.nayagram.mirahai.ui.orb.OrbState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages one live Gemini voice conversation, audio routing, tool loop, 10s silence timeout,
 * voice-switch reconnection, and up to 2 transient reconnect retries.
 */
class LiveVoiceSession(
    private val context: Context,
    private val prefs: JarvisPreferences,
    private val toolDispatcher: ToolDispatcher,
    private val onStateChanged: (OrbState) -> Unit,
    private val onAudioLevel: (Float) -> Unit,
    private val onPhoneTaskRunning: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val onSessionFinished: () -> Unit,
    private val onLiveStateChanged: (LiveVoiceState) -> Unit = {},
    private val onRecovering: (Boolean, String?) -> Unit = { _, _ -> },
    private val onActivityEvent: (ActivityCategory, ActivityStatus, String, String) -> Unit = { _, _, _, _ -> }
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioRouter = AudioSessionRouter(context)
    private val micRecorder = MicRecorder()
    private val pcmPlayer = PcmPlayer(
        onLevel = { level ->
            if (currentState == OrbState.SPEAKING) {
                onAudioLevel(level)
            }
        },
        onPlaybackStateChanged = { playing ->
            val next = LiveVoiceSessionPolicy.onPlaybackChanged(
                current = liveState,
                isPlaying = playing,
                toolRunning = toolRunning.get()
            )
            if (playing || (currentState == OrbState.SPEAKING && !toolRunning.get())) {
                markActivity()
            }
            if (next != liveState) {
                updateLiveState(next)
            }
        }
    )

    private val active = AtomicBoolean(false)
    private val toolRunning = AtomicBoolean(false)
    private val pendingVoiceReconnect = AtomicBoolean(false)

    @Volatile
    private var liveState: LiveVoiceState = LiveVoiceState.DISCONNECTED
    @Volatile
    private var currentState: OrbState = OrbState.STANDBY
    @Volatile
    private var sessionHadError = false
    @Volatile
    private var lastActivityMs: Long = SystemClock.elapsedRealtime()
    @Volatile
    private var reconnectCount = 0
    @Volatile
    private var setupCompleted = false
    @Volatile
    private var fellBackToWebSocket = false
    @Volatile
    private var recovering = false

    // Serializes client replacement/teardown with callbacks that enqueue audio.
    // This prevents an old socket callback from feeding the replacement session.
    private val clientLock = Any()

    // Prevents a stale tool coroutine from entering dispatch after reconnect reset.
    // Cancellation is requested before taking this lock so an in-flight dispatch can exit.
    private val toolExecutionLock = Any()

    @Volatile
    private var client: LiveTransportClient? = null
    private var silenceWatchJob: Job? = null

    fun start() {
        if (!active.compareAndSet(false, true)) return
        fellBackToWebSocket = false
        val useFirebaseLive = prefs.useFirebaseLiveVoice()
        val apiKey = if (useFirebaseLive) null else prefs.getApiKey()
        sessionHadError = false
        if (!LiveTransportConfig.isVoiceReady(useFirebaseLive, apiKey)) {
            failAndStop("add your api key in settings")
            return
        }

        synchronized(toolExecutionLock) {
            toolDispatcher.resetTaskState()
        }
        audioRouter.acquire()
        ChimePlayer.playConnectChime()
        pcmPlayer.start()
        onRecovering(false, null)
        recovering = false
        onActivityEvent(ActivityCategory.VOICE, ActivityStatus.STARTED, "Voice session started", "Connecting to live voice service")
        updateLiveState(LiveVoiceState.CONNECTING)
        markActivity()

        val micStarted = micRecorder.start(
            onChunk = { pcm ->
                // Keep the active/setup check and transport selection atomic with
                // reconnect/stop so a captured microphone chunk cannot enter a
                // replacement session after the client has been swapped.
                synchronized(clientLock) {
                    if (active.get() && setupCompleted) {
                        client?.sendAudioChunk(pcm)
                    }
                }
            },
            onLevel = { level ->
                if (level > SPEECH_ACTIVITY_THRESHOLD) {
                    markActivity()
                }
                if (currentState == OrbState.LISTENING) {
                    onAudioLevel(level)
                }
            },
            onError = { err ->
                failAndStop(err)
            }
        )

        if (!micStarted) {
            sessionHadError = true
            stopInternal(notify = true)
            return
        }

        connectSocket(apiKey, useFirebaseLive)
        startSilenceWatchdog()
    }

    fun stop() {
        toolDispatcher.cancel()
        stopInternal(notify = true)
    }

    /**
     * Interrupts current spoken playback immediately without ending the live session.
     * Lets the user say the next request naturally in a continuous conversation.
     */
    fun stopSpeaking() {
        if (!active.get()) return
        markActivity()
        pcmPlayer.interrupt()
        onAudioLevel(0f)
        val next = LiveVoiceSessionPolicy.onUserInterrupt(
            current = liveState,
            setupCompleted = setupCompleted,
            toolRunning = toolRunning.get()
        )
        updateLiveState(next)
    }

    fun requestVoiceReconnect() {
        pendingVoiceReconnect.set(true)
    }

    private fun connectSocket(apiKey: String?, useFirebaseLive: Boolean) {
        if (!active.get()) return
        setupCompleted = false
        val transport = LiveTransportConfig.resolveTransport(useFirebaseLive)
        val newClient = LiveTransportClient(
            transport = transport,
            context = context,
            scope = scope
        )
        synchronized(clientLock) {
            if (!active.get()) {
                newClient.close(1000, "session_inactive")
                return
            }
            client = newClient
        }

        val languagePref = prefs.getLanguage()
        val memoryContext = runCatching {
            org.nayagram.mirahai.data.MirahMemoryStore(context).buildPromptContext()
        }.getOrDefault("")
        val prompt = PromptBuilder.build(
            userName = prefs.getUserName(),
            language = languagePref,
            persona = prefs.getPersona(),
            userMemoryContext = memoryContext,
            userSkillsContext = prefs.getUserSkillsContext()
        )

        newClient.connect(
            apiKey = apiKey,
            voiceName = prefs.getVoice(),
            systemInstruction = prompt,
            languageCode = LiveTransportConfig.speechLanguageCode(languagePref),
            includeTools = true,
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    if (client !== newClient) return
                    val wasRecovering = recovering
                    setupCompleted = true
                    reconnectCount = 0
                    recovering = false
                    if (wasRecovering) {
                        onRecovering(false, null)
                        onActivityEvent(ActivityCategory.RECOVERY, ActivityStatus.COMPLETED, "Connection restored", RecoveryPolicy.MSG_RESTORED)
                    } else {
                        onActivityEvent(ActivityCategory.VOICE, ActivityStatus.INFO, "Voice ready", "Listening for speech")
                    }
                    markActivity()
                    if (!pcmPlayer.isPlaying() && !toolRunning.get()) {
                        updateLiveState(LiveVoiceState.LISTENING)
                    }
                }

                override fun onAudioChunk(pcmBytes: ByteArray) {
                    // Keep identity validation and enqueue atomic against reconnect/stop.
                    synchronized(clientLock) {
                        if (!active.get() || client !== newClient) return
                        markActivity()
                        pcmPlayer.enqueue(pcmBytes)
                    }
                }

                override fun onInterrupted() {
                    if (client !== newClient) return
                    markActivity()
                    pcmPlayer.interrupt()
                    if (pendingVoiceReconnect.getAndSet(false)) {
                        reconnectQuietly()
                        return
                    }
                    if (!toolRunning.get()) {
                        updateLiveState(LiveVoiceState.LISTENING)
                    }
                }

                override fun onTurnComplete() {
                    if (client !== newClient) return
                    markActivity()
                    if (pendingVoiceReconnect.getAndSet(false)) {
                        scope.launch {
                            // The confirmation turn gets the full drain window. If audio
                            // is still queued after the timeout, flush it before reconnecting
                            // so the old voice cannot overlap the replacement session.
                            val drained = pcmPlayer.awaitDrain(6_000L)
                            if (!drained) {
                                pcmPlayer.interrupt()
                            }
                            if (active.get()) reconnectQuietly()
                        }
                    }
                }

                override fun onInputTranscription(text: String) {
                    if (client !== newClient) return
                    markActivity()
                }

                override fun onToolCalls(calls: List<GeminiLiveClient.FunctionCallItem>) {
                    if (client !== newClient) return
                    handleToolCalls(calls, newClient)
                }

                override fun onGoAway() {
                    if (client !== newClient) return
                    scheduleTransientReconnect(newClient, "server going away")
                }

                override fun onClosed(code: Int, reason: String) {
                    if (client !== newClient) return
                    if (!active.get()) return
                    if (code == 1001) {
                        scheduleTransientReconnect(newClient, "server going away")
                        return
                    }
                    if (code != 1000) {
                        val note = if (reason.isNotBlank()) "ws $code ${reason.take(20)}" else "ws $code"
                        failAndStop(note)
                        return
                    }
                    stopInternal(notify = true)
                }

                override fun onFailure(errorSummary: String, isTransient: Boolean) {
                    if (client !== newClient) return
                    if (!active.get()) return
                    if (shouldFallbackToWebSocket(useFirebaseLive, errorSummary)) {
                        fallbackToWebSocket(newClient)
                        return
                    }
                    if (isTransient) {
                        scheduleTransientReconnect(newClient, errorSummary)
                    } else {
                        failAndStop(errorSummary)
                    }
                }
            }
        )
    }

    private fun handleToolCalls(
        calls: List<GeminiLiveClient.FunctionCallItem>,
        sourceClient: LiveTransportClient
    ) {
        scope.launch {
            // A reconnect can replace the socket while a tool is still running.
            // Ignore work from an obsolete session before it can affect the new one.
            if (!active.get() || client !== sourceClient) return@launch

            toolRunning.set(true)
            markActivity()
            updateLiveState(LiveVoiceState.THINKING)

            val hasPhoneTask = calls.any { toolDispatcher.isPhoneTaskTool(it.name) }
            if (hasPhoneTask) {
                onPhoneTaskRunning(true)
            }

            val responses = ArrayList<Pair<GeminiLiveClient.FunctionCallItem, JsonObject>>(calls.size)
            try {
                for (call in calls) {
                    val result = synchronized(toolExecutionLock) {
                        // Recheck inside the lock: reconnect may have detached this client
                        // while this coroutine was waiting to enter the dispatcher.
                        if (!active.get() || client !== sourceClient) {
                            null
                        } else {
                            toolDispatcher.dispatch(call.name, call.args)
                        }
                    } ?: break
                    if (!active.get() || client !== sourceClient) break
                    responses.add(call to result)
                    markActivity()
                }
            } finally {
                // Do not let an old tool coroutine clear the busy state or UI
                // indicator belonging to a replacement Live session.
                if (client === sourceClient) {
                    toolRunning.set(false)
                    if (hasPhoneTask) {
                        onPhoneTaskRunning(false)
                    }
                }
            }

            // Function responses must go back to the socket that issued the calls.
            // Never send stale call IDs to a newly connected session.
            if (active.get() && client === sourceClient && responses.isNotEmpty()) {
                sourceClient.sendToolResponses(responses)
                if (!pcmPlayer.isPlaying()) {
                    updateLiveState(if (setupCompleted) LiveVoiceState.LISTENING else LiveVoiceState.CONNECTING)
                }
            }
        }
    }

    private fun shouldFallbackToWebSocket(useFirebaseLive: Boolean, errorSummary: String): Boolean {
        if (!useFirebaseLive || fellBackToWebSocket) return false
        val savedKey = prefs.getApiKey()
        if (savedKey.isNullOrBlank()) return false
        val lower = errorSummary.lowercase()
        val offline = lower.contains("no internet") || lower.contains("unable to resolve host") || lower.contains("unknownhost")
        return !offline
    }

    private fun fallbackToWebSocket(sourceClient: LiveTransportClient) {
        val savedKey = prefs.getApiKey()
        if (savedKey.isNullOrBlank() || !active.get() || client !== sourceClient) return
        fellBackToWebSocket = true
        recovering = true
        onRecovering(true, RecoveryPolicy.MSG_CHECKING)
        onActivityEvent(ActivityCategory.RECOVERY, ActivityStatus.RECOVERING, "Switching voice transport", RecoveryPolicy.MSG_CHECKING)
        val previous = synchronized(clientLock) {
            if (client !== sourceClient) return
            client = null
            sourceClient
        }
        previous.close(1000, "fallback_ws")
        reconnectCount = 0
        updateLiveState(LiveVoiceState.CONNECTING)
        connectSocket(savedKey, useFirebaseLive = false)
    }

    private fun scheduleTransientReconnect(sourceClient: LiveTransportClient, reason: String) {
        if (!active.get() || client !== sourceClient) return
        val decision = RecoveryPolicy.planSessionRecovery(
            rawError = reason,
            attemptsAlreadyMade = reconnectCount,
            isTransientHint = true,
            isDestructiveAction = false
        )
        if (!decision.shouldRetry) {
            recovering = false
            onRecovering(false, null)
            onActivityEvent(ActivityCategory.RECOVERY, ActivityStatus.FAILED, "Reconnect stopped", decision.userMessage)
            failAndStop(decision.userMessage)
            return
        }
        reconnectCount = decision.attemptNumber
        recovering = true
        onRecovering(true, decision.userMessage)
        onActivityEvent(ActivityCategory.RECOVERY, ActivityStatus.RECOVERING, "Reconnecting voice", decision.userMessage)
        scope.launch {
            delay(decision.delayMs)
            if (active.get() && client === sourceClient) {
                reconnectQuietly()
            }
        }
    }

    @Synchronized
    private fun reconnectQuietly() {
        if (!active.get()) return
        val useFirebaseLive = prefs.useFirebaseLiveVoice() && !fellBackToWebSocket
        val apiKey = if (useFirebaseLive) null else prefs.getApiKey()
        if (!LiveTransportConfig.isVoiceReady(useFirebaseLive, apiKey)) {
            failAndStop("add your api key in settings")
            return
        }

        // Detach the old session before closing it. Async callbacks from OkHttp or
        // Firebase Live must never terminate or mutate the replacement session.
        val previous = synchronized(clientLock) {
            val old = client
            client = null
            old
        }
        // Interrupt any old-session tool before resetting task-scoped dispatcher state.
        // The execution lock ensures a queued stale coroutine cannot run after the reset.
        toolDispatcher.cancel()
        synchronized(toolExecutionLock) {
            toolDispatcher.resetTaskState()
            toolRunning.set(false)
            onPhoneTaskRunning(false)
        }
        previous?.close(1000, "reconnect")

        if (active.get()) {
            updateLiveState(LiveVoiceState.CONNECTING)
            connectSocket(apiKey, useFirebaseLive)
        }
    }

    private fun startSilenceWatchdog() {
        silenceWatchJob?.cancel()
        silenceWatchJob = scope.launch {
            while (isActive && active.get()) {
                delay(500L)
                val idleMs = SystemClock.elapsedRealtime() - lastActivityMs
                val busy = pcmPlayer.isPlaying() || toolRunning.get()
                if (!busy && idleMs >= SILENCE_TIMEOUT_MS) {
                    stopInternal(notify = true)
                    break
                }
            }
        }
    }

    private fun stopInternal(notify: Boolean) {
        if (!active.getAndSet(false)) return
        silenceWatchJob?.cancel()
        silenceWatchJob = null
        val previous = synchronized(clientLock) {
            val old = client
            client = null
            old
        }
        // Teardown must invalidate in-flight tool work as well as the transport.
        toolDispatcher.cancel()
        synchronized(toolExecutionLock) {
            toolRunning.set(false)
            onPhoneTaskRunning(false)
        }
        runCatching { previous?.close(1000, "session_end") }
        micRecorder.stop()
        pcmPlayer.stop()
        audioRouter.release()
        recovering = false
        onRecovering(false, null)
        onPhoneTaskRunning(false)
        onAudioLevel(0f)
        if (!sessionHadError) {
            onActivityEvent(ActivityCategory.VOICE, ActivityStatus.COMPLETED, "Voice session ended", "Session closed cleanly")
        }
        updateLiveState(LiveVoiceSessionPolicy.onStopped(sessionHadError))
        if (notify) {
            onSessionFinished()
        }
    }

    private fun failAndStop(rawError: String) {
        sessionHadError = true
        recovering = false
        onRecovering(false, null)
        val safe = LiveVoiceSessionPolicy.sanitizeErrorSummary(rawError)
        onActivityEvent(ActivityCategory.VOICE, ActivityStatus.FAILED, "Voice session interrupted", safe)
        onError(safe)
        stopInternal(notify = true)
    }

    private fun markActivity() {
        lastActivityMs = SystemClock.elapsedRealtime()
    }

    private fun updateLiveState(newState: LiveVoiceState) {
        liveState = newState
        currentState = newState.toOrbState()
        onLiveStateChanged(newState)
        onStateChanged(currentState)
    }

    companion object {
        private const val SILENCE_TIMEOUT_MS = 10_000L
        private const val SPEECH_ACTIVITY_THRESHOLD = 0.06f
        private const val MAX_RECONNECTS = RecoveryPolicy.MAX_TRANSIENT_RETRIES
    }
}
