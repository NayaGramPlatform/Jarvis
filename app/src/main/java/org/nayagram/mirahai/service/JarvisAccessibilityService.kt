package org.nayagram.mirahai.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import org.nayagram.mirahai.cursor.AccessibilityActionCursorOverlay
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.WindowManager
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.data.JarvisPreferences

/**
 * Accessibility service backing ScreenInspector and screen-control tools on a dedicated HandlerThread.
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Tear down any stale dispatcher before publishing this service instance.
        synchronized(lifecycleLock) {
            inspectorActive = false
            serviceHandler = null
            handlerThread?.quitSafely()

            val thread = HandlerThread("JarvisAccessibilityThread").apply { start() }
            handlerThread = thread
            serviceHandler = Handler(thread.looper)
            inspectorActive = true
            cursorOverlay = AccessibilityActionCursorOverlay(this).also { overlay ->
                runCatching {
                    val p = JarvisPreferences(this)
                    overlay.applyStyle(
                        theme = AirMousePolicy.SparkleTheme.fromId(p.getAirMouseSparkleTheme()),
                        size = AirMousePolicy.CursorSize.fromId(p.getAirMouseCursorSize()),
                        sparkleEnabled = p.isAirMouseSparkleEffectsEnabled()
                    )
                }
            }
            instance = this
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen state is inspected on demand via rootInActiveWindow.
    }

    override fun onInterrupt() {
        cursorOverlay?.hide()
    }

    override fun onDestroy() {
        // Invalidate queued work before shutting down the looper. quitSafely()
        // drains already-queued messages, so callers must also check this flag.
        val overlay = cursorOverlay
        cursorOverlay = null
        overlay?.hide()
        val thread = synchronized(lifecycleLock) {
            inspectorActive = false
            val oldThread = handlerThread
            serviceHandler = null
            if (instance === this) {
                instance = null
            }
            handlerThread = null
            oldThread
        }
        thread?.quitSafely()
        super.onDestroy()
    }

    fun getInspectorHandler(): Handler? = serviceHandler

    /** Displays a real, touch-passthrough cursor event over other apps while Accessibility is active. */
    fun showCursorEvent(event: ActionCursorEvent) {
        if (!inspectorActive) return
        cursorOverlay?.showEvent(event)
    }

    /** Immediately fades out and detaches the Accessibility cursor overlay. */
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
    }

    private fun resolveRealScreenBounds(): Pair<Float, Float> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val b = wm.currentWindowMetrics.bounds
            b.width().toFloat().coerceAtLeast(1f) to b.height().toFloat().coerceAtLeast(1f)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.toFloat().coerceAtLeast(1f) to dm.heightPixels.toFloat().coerceAtLeast(1f)
        }
    }

    /**
     * Dispatches a single real user-authorized tap via AccessibilityService.dispatchGesture.
     * Caller MUST enforce AirMousePolicy.isGestureDispatchAllowed(...) first.
     */
    fun dispatchAirMouseTap(
        normX: Float,
        normY: Float,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val handler = serviceHandler ?: return false
        val (w, h) = resolveRealScreenBounds()
        val px = (AirMousePolicy.clampNormalized(normX) * w).coerceIn(1f, w - 1f)
        val py = (AirMousePolicy.clampNormalized(normY) * h).coerceIn(1f, h - 1f)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 48L)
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

    /**
     * Dispatches a smooth user-authorized swipe/drag via AccessibilityService.dispatchGesture.
     */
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
        val sx = (AirMousePolicy.clampNormalized(fromNormX) * w).coerceIn(1f, w - 1f)
        val sy = (AirMousePolicy.clampNormalized(fromNormY) * h).coerceIn(1f, h - 1f)
        val ex = (AirMousePolicy.clampNormalized(toNormX) * w).coerceIn(1f, w - 1f)
        val ey = (AirMousePolicy.clampNormalized(toNormY) * h).coerceIn(1f, h - 1f)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 800L))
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

    /** True only while this exact handler belongs to the live service instance. */
    fun isInspectorHandlerCurrent(handler: Handler): Boolean = synchronized(lifecycleLock) {
        inspectorActive && instance === this && serviceHandler === handler &&
            handlerThread?.isAlive == true
    }

    /**
     * Linearizes an operation against service teardown. If teardown wins the
     * lock, the operation is rejected; if the operation wins, teardown waits
     * until that operation has finished before invalidating the dispatcher.
     */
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

    /** Dispatches a gesture only while this exact service dispatcher is current. */
    fun dispatchGestureIfInspectorHandlerCurrent(
        handler: Handler,
        gesture: android.accessibilityservice.GestureDescription,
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

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
