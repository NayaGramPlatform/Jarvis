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

    @Volatile
    private var inspectorActive = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Tear down any stale dispatcher before publishing this service instance.
        inspectorActive = false
        serviceHandler = null
        handlerThread?.quitSafely()

        val thread = HandlerThread("JarvisAccessibilityThread").apply { start() }
        handlerThread = thread
        serviceHandler = Handler(thread.looper)
        inspectorActive = true
        instance = this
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
        inspectorActive = false
        val thread = handlerThread
        serviceHandler = null
        if (instance === this) {
            instance = null
        }
        handlerThread = null
        thread?.quitSafely()
        super.onDestroy()
    }

    fun getInspectorHandler(): Handler? = serviceHandler

    /** True only while this exact handler belongs to the live service instance. */
    fun isInspectorHandlerCurrent(handler: Handler): Boolean {
        return inspectorActive && instance === this && serviceHandler === handler &&
            handlerThread?.isAlive == true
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
