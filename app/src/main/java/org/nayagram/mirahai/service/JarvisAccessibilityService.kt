package org.nayagram.mirahai.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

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
            instance = this
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen state is inspected on demand via rootInActiveWindow.
    }

    override fun onInterrupt() {
        // Nothing ongoing to interrupt.
    }

    override fun onDestroy() {
        // Invalidate queued work before shutting down the looper. quitSafely()
        // drains already-queued messages, so callers must also check this flag.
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
