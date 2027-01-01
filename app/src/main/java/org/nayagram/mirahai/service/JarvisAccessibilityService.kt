package org.nayagram.mirahai.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.audio.RoboticSoundEngine
import org.nayagram.mirahai.cursor.AccessibilityActionCursorOverlay
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.cursor.FloatingAirMouseOverlay
import org.nayagram.mirahai.data.JarvisPreferences

/**
 * Accessibility service backing ScreenInspector, authorized screen-control tools,
 * transient AI action cursor, and the persistent system-wide Mirah AirMouse
 * (floating handle + trackpad + real dispatchGesture click/long-press/swipe/scroll).
 */
class JarvisAccessibilityService : AccessibilityService() {

    @Volatile
    private var handlerThread: HandlerThread? = null

    @Volatile
    private var serviceHandler: Handler? = null

    private val lifecycleLock = Any()

    @Volatile
    private var inspectorActive = false

    @Volatile
    private var cursorOverlay: AccessibilityActionCursorOverlay? = null

    @Volatile
    private var airMouseOverlay: FloatingAirMouseOverlay? = null

    @Volatile
    private var localSoundEngine: RoboticSoundEngine? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        synchronized(lifecycleLock) {
            inspectorActive = false
            serviceHandler = null
            handlerThread?.quitSafely()
            val thread = HandlerThread("JarvisAccessibilityThread").apply { start() }
            handlerThread = thread
            serviceHandler = Handler(thread.looper)
            inspectorActive = true
            val prefs = runCatching { JarvisPreferences(this) }.getOrNull()
            localSoundEngine = if (prefs != null) {
                runCatching { RoboticSoundEngine(this, prefs) }.getOrNull()
            } else {
                null
            }
            cursorOverlay = AccessibilityActionCursorOverlay(this).also { overlay ->
                if (prefs != null) {
                    overlay.applyStyle(
                        theme = AirMousePolicy.SparkleTheme.fromId(prefs.getAirMouseSparkleTheme()),
                        size = AirMousePolicy.CursorSize.fromId(prefs.getAirMouseCursorSize()),
                        sparkleEnabled = prefs.isAirMouseSparkleEffectsEnabled()
                    )
                }
            }
            airMouseOverlay = FloatingAirMouseOverlay(
                context = this,
                onDispatchTap = { nx, ny, cb -> dispatchAirMouseTap(nx, ny, cb) },
                onDispatchLongPress = { nx, ny, cb -> dispatchAirMouseLongPress(nx, ny, onComplete = cb) },
                onDispatchSwipe = { fx, fy, tx, ty, dur, cb -> dispatchAirMouseSwipe(fx, fy, tx, ty, dur, cb) },
                onPlayClickSound = {
                    val p = runCatching { JarvisPreferences(this) }.getOrNull()
                    if (p == null || p.isCursorSoundEnabled()) {
                        localSoundEngine?.play(RoboticSoundCue.AIR_MOUSE_CLICK)
                    }
                },
                onRequestPauseChanged = { /* state reflected via snapshotFlow */ },
                onPerformBack = { performGlobalAction(GLOBAL_ACTION_BACK) },
                onPerformHome = { performGlobalAction(GLOBAL_ACTION_HOME) },
                onSnapshotChanged = { snap -> _airMouseSnapshotFlow.value = snap }
            ).also { air ->
                if (prefs != null) {
                    air.applyConfig(
                        theme = AirMousePolicy.SparkleTheme.fromId(prefs.getAirMouseSparkleTheme()),
                        size = AirMousePolicy.CursorSize.fromId(prefs.getAirMouseCursorSize()),
                        sensitivity = AirMousePolicy.Sensitivity.fromId(prefs.getAirMouseSensitivity()),
                        sparkleEnabled = prefs.isAirMouseSparkleEffectsEnabled(),
                        soundEnabled = prefs.isCursorSoundEnabled(),
                        systemGesturesEnabled = prefs.isAirMouseGesturesEnabled()
                    )
                }
            }
            instance = this
            _serviceConnectedFlow.value = true
            // Auto-restore persistent floating AirMouse across service rebinds when user left it ON.
            if (prefs != null && AirMousePolicy.shouldAutoRestoreOverlay(
                    floatingCursorEnabled = prefs.isFloatingCursorEnabled(),
                    airMouseRequested = prefs.isAirMouseActiveRequested(),
                    serviceConnected = true
                )
            ) {
                airMouseOverlay?.start(expandTrackpad = false)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        airMouseOverlay?.onConfigurationChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen state is inspected on demand via rootInActiveWindow.
    }

    override fun onInterrupt() {
        cursorOverlay?.hide()
        airMouseOverlay?.setPaused(true)
    }

    override fun onDestroy() {
        val overlay = cursorOverlay
        cursorOverlay = null
        overlay?.hide()

        val air = airMouseOverlay
        airMouseOverlay = null
        air?.stop()
        _airMouseSnapshotFlow.value = FloatingAirMouseOverlay.OverlaySnapshot()

        val sound = localSoundEngine
        localSoundEngine = null
        runCatching { sound?.release() }

        val thread = synchronized(lifecycleLock) {
            inspectorActive = false
            val oldThread = handlerThread
            serviceHandler = null
            if (instance === this) {
                instance = null
                _serviceConnectedFlow.value = false
            }
            handlerThread = null
            oldThread
        }
        thread?.quitSafely()
        super.onDestroy()
    }

    fun getInspectorHandler(): Handler? = serviceHandler

    /** Launches the persistent system-wide floating AirMouse pointer, handle, and trackpad. */
    fun startFloatingAirMouse(expandTrackpad: Boolean = true): Boolean {
        if (!inspectorActive) return false
        val air = airMouseOverlay ?: return false
        syncAirMousePreferences()
        val ok = air.start(expandTrackpad = expandTrackpad)
        if (ok) {
            runCatching { JarvisPreferences(this).setAirMouseActiveRequested(true) }
        }
        _airMouseSnapshotFlow.value = air.snapshotFlow.value
        return ok
    }

    fun stopFloatingAirMouse() {
        runCatching { JarvisPreferences(this).setAirMouseActiveRequested(false) }
        airMouseOverlay?.stop()
        _airMouseSnapshotFlow.value = FloatingAirMouseOverlay.OverlaySnapshot()
    }

    fun setFloatingAirMousePaused(paused: Boolean) {
        airMouseOverlay?.setPaused(paused)
    }

    fun isFloatingAirMouseActive(): Boolean = airMouseOverlay?.snapshotFlow?.value?.active == true

    fun syncAirMousePreferences() {
        val prefs = runCatching { JarvisPreferences(this) }.getOrNull() ?: return
        val theme = AirMousePolicy.SparkleTheme.fromId(prefs.getAirMouseSparkleTheme())
        val size = AirMousePolicy.CursorSize.fromId(prefs.getAirMouseCursorSize())
        val sensitivity = AirMousePolicy.Sensitivity.fromId(prefs.getAirMouseSensitivity())
        val sparkle = prefs.isAirMouseSparkleEffectsEnabled()
        val sound = prefs.isCursorSoundEnabled()
        val gestures = prefs.isAirMouseGesturesEnabled()
        cursorOverlay?.applyStyle(theme, size, sparkle)
        airMouseOverlay?.applyConfig(
            theme = theme,
            size = size,
            sensitivity = sensitivity,
            sparkleEnabled = sparkle,
            soundEnabled = sound,
            systemGesturesEnabled = gestures
        )
    }

    /** Returns the live Flow from the attached floating AirMouse overlay, if present. */
    fun currentAirMouseFlow(): StateFlow<FloatingAirMouseOverlay.OverlaySnapshot> =
        airMouseOverlay?.snapshotFlow ?: _airMouseSnapshotFlow.asStateFlow()

    /** Displays a real, touch-passthrough cursor event over other apps while Accessibility is active. */
    fun showCursorEvent(event: ActionCursorEvent) {
        if (!inspectorActive) return
        cursorOverlay?.showEvent(event)
    }

    /** Immediately fades out and detaches the transient AI cursor overlay. */
    fun hideCursor() {
        cursorOverlay?.hide()
    }

    /** Updates the Mirah AirMouse visual sparkle theme, cursor size, and click FX toggle live. */
    fun applyAirMouseStyle(
        theme: AirMousePolicy.SparkleTheme,
        size: AirMousePolicy.CursorSize,
        sparkleEnabled: Boolean
    ) {
        cursorOverlay?.applyStyle(theme, size, sparkleEnabled)
        syncAirMousePreferences()
    }

    private fun resolveRealScreenBounds(): Pair<Float, Float> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val b = wm.maximumWindowMetrics.bounds
            b.width().toFloat().coerceAtLeast(1f) to b.height().toFloat().coerceAtLeast(1f)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.toFloat().coerceAtLeast(1f) to dm.heightPixels.toFloat().coerceAtLeast(1f)
        }
    }

    /**
     * Dispatches a single real user-authorized tap via AccessibilityService.dispatchGesture.
     */
    fun dispatchAirMouseTap(
        normX: Float,
        normY: Float,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val handler = serviceHandler ?: return false
        val (w, h) = resolveRealScreenBounds()
        val (px, py) = AirMousePolicy.resolveClickPixels(normX, normY, w, h)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, AirMousePolicy.TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureIfInspectorHandlerCurrent(
            handler = handler,
            gesture = gesture,
            callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(false)
                }
            }
        )
    }

    /** Dispatches a real user-authorized long-press (650ms hold) at the exact pointer tip. */
    fun dispatchAirMouseLongPress(
        normX: Float,
        normY: Float,
        durationMs: Long = AirMousePolicy.LONG_PRESS_DURATION_MS,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val handler = serviceHandler ?: return false
        val (w, h) = resolveRealScreenBounds()
        val (px, py) = AirMousePolicy.resolveClickPixels(normX, normY, w, h)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(450L, 1400L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureIfInspectorHandlerCurrent(
            handler = handler,
            gesture = gesture,
            callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(false)
                }
            }
        )
    }

    /** Dispatches a real vertical scroll gesture anchored at the pointer position. */
    fun dispatchAirMouseScroll(
        anchorNormX: Float,
        anchorNormY: Float,
        scrollDown: Boolean,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val (from, to) = AirMousePolicy.computeScrollEndpoints(anchorNormX, anchorNormY, scrollDown)
        return dispatchAirMouseSwipe(
            fromNormX = from.first,
            fromNormY = from.second,
            toNormX = to.first,
            toNormY = to.second,
            durationMs = AirMousePolicy.SCROLL_DURATION_MS,
            onComplete = onComplete
        )
    }

    /** Dispatches a smooth user-authorized swipe/drag via AccessibilityService.dispatchGesture. */
    fun dispatchAirMouseSwipe(
        fromNormX: Float,
        fromNormY: Float,
        toNormX: Float,
        toNormY: Float,
        durationMs: Long = AirMousePolicy.DEFAULT_SWIPE_DURATION_MS,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val handler = serviceHandler ?: return false
        val (w, h) = resolveRealScreenBounds()
        val (sx, sy) = AirMousePolicy.resolveClickPixels(fromNormX, fromNormY, w, h)
        val (ex, ey) = AirMousePolicy.resolveClickPixels(toNormX, toNormY, w, h)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 900L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureIfInspectorHandlerCurrent(
            handler = handler,
            gesture = gesture,
            callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onComplete?.invoke(false)
                }
            }
        )
    }

    fun isInspectorHandlerCurrent(handler: Handler): Boolean = synchronized(lifecycleLock) {
        inspectorActive && instance === this && serviceHandler === handler &&
            handlerThread?.isAlive == true
    }

    fun <T> runIfInspectorHandlerCurrent(handler: Handler, block: () -> T): T? {
        return synchronized(lifecycleLock) {
            if (!inspectorActive || instance !== this || serviceHandler !== handler ||
                handlerThread?.isAlive != true
            ) {
                null
            } else {
                block()
            }
        }
    }

    fun dispatchGestureIfInspectorHandlerCurrent(
        handler: Handler,
        gesture: GestureDescription,
        callback: AccessibilityService.GestureResultCallback,
    ): Boolean {
        return synchronized(lifecycleLock) {
            if (!inspectorActive || instance !== this || serviceHandler !== handler ||
                handlerThread?.isAlive != true
            ) {
                false
            } else {
                dispatchGesture(gesture, callback, handler)
            }
        }
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        private val _serviceConnectedFlow = MutableStateFlow(false)
        val serviceConnectedFlow: StateFlow<Boolean> = _serviceConnectedFlow.asStateFlow()

        private val _airMouseSnapshotFlow = MutableStateFlow(FloatingAirMouseOverlay.OverlaySnapshot())

        /** True when the user turned ON the service in Android Settings (even if still binding). */
        fun isEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        /** True if actively connected OR enabled in Android Accessibility Settings. */
        fun isEnabled(context: Context): Boolean = instance != null || isEnabledInSettings(context)

        /** True ONLY when the Android OS has genuinely bound and connected the service instance. */
        fun isConnected(): Boolean = instance != null

        /** Computes the honest AirMouse lifecycle state right now. */
        fun resolveAirMouseState(context: Context): AirMousePolicy.AirMouseState {
            val settingsOn = isEnabledInSettings(context)
            val connected = instance != null
            val snap = instance?.currentAirMouseFlow()?.value
            return AirMousePolicy.resolveServiceState(
                settingsEnabled = settingsOn,
                serviceConnected = connected,
                pointerActive = snap?.active == true,
                gestureRunning = snap?.gestureRunning == true,
                paused = snap?.paused == true,
                lastActionFailed = snap?.lastActionFailed == true
            )
        }
    }
}
